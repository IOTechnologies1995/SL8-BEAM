package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ConversationEntity
import com.example.data.local.ScheduledMessageEntity
import com.example.data.repository.BeamRepository
import com.example.model.ChannelType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScheduledUiState(
    val scheduledBeams: List<ScheduledMessageEntity> = emptyList(),
    val conversations: List<ConversationEntity> = emptyList(),
    val statusBanner: String? = null
)

class ScheduledViewModel(
    private val repository: BeamRepository
) : ViewModel() {

    private val _statusBanner = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ScheduledUiState> = combine(
        repository.observeScheduledBeams(),
        repository.observeConversations(),
        _statusBanner
    ) { beams, convs, banner ->
        ScheduledUiState(
            scheduledBeams = beams,
            conversations = convs,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ScheduledUiState()
    )

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun dispatchNow(scheduled: ScheduledMessageEntity) {
        viewModelScope.launch {
            repository.dispatchScheduledNow(scheduled).fold(
                onSuccess = { _statusBanner.value = it },
                onFailure = { _statusBanner.value = it.message ?: "Dispatch failed" }
            )
        }
    }

    fun cancelBeam(scheduled: ScheduledMessageEntity) {
        viewModelScope.launch {
            repository.cancelScheduledBeam(scheduled)
            _statusBanner.value = "Scheduled beam aborted"
        }
    }

    fun deleteBeam(id: String) {
        viewModelScope.launch {
            repository.deleteScheduledBeam(id)
        }
    }

    fun scheduleForConversation(
        conversation: ConversationEntity,
        body: String,
        scheduledAtMillis: Long,
        channelType: ChannelType
    ) {
        viewModelScope.launch {
            repository.scheduleMessage(
                conversation = conversation,
                body = body,
                attachments = emptyList(),
                scheduledAtMillis = scheduledAtMillis,
                channelType = channelType
            ).fold(
                onSuccess = { _statusBanner.value = "Beam armed for ${conversation.title}" },
                onFailure = { _statusBanner.value = it.message ?: "Failed to schedule beam" }
            )
        }
    }

    class Factory(private val repository: BeamRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScheduledViewModel(repository) as T
        }
    }
}
