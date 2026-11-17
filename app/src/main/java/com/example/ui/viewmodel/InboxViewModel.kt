package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.dispatch.BeamPermissionStatus
import com.example.data.local.ConversationEntity
import com.example.data.repository.BeamRepository
import com.example.model.ChannelType
import com.example.model.EmailBridgeConfig
import com.example.model.InboxFilter
import com.example.model.RecipientInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class InboxUiState(
    val conversations: List<ConversationEntity> = emptyList(),
    val allCount: Int = 0,
    val selectedFilter: InboxFilter = InboxFilter.ALL,
    val searchQuery: String = "",
    val activeBridgesCount: Int = 0,
    val emailLinked: Boolean = false,
    val discordLinked: Boolean = false,
    val messengerLinked: Boolean = false,
    val permissionStatus: BeamPermissionStatus = BeamPermissionStatus(
        notificationsGranted = false,
        sendSmsGranted = false,
        readSmsGranted = false,
        receiveSmsGranted = false,
        receiveMmsGranted = false,
        readPhoneStateGranted = false,
        isDefaultSmsApp = false
    ),
    val shouldShowOnboarding: Boolean = false,
    val isSyncing: Boolean = false,
    val onboardingFeedback: String? = null,
    val statusBanner: String? = null
)

class InboxViewModel(
    private val repository: BeamRepository
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(InboxFilter.ALL)
    private val _permissionStatus = MutableStateFlow(repository.getPermissionStatus())
    private val _isSyncing = MutableStateFlow(false)
    private val _onboardingFeedback = MutableStateFlow<String?>(null)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private data class MetaState(
        val query: String,
        val filter: InboxFilter,
        val perm: BeamPermissionStatus,
        val syncing: Boolean,
        val feedback: String?,
        val banner: String?
    )

    private val metaFlow = combine(
        _searchQuery,
        _selectedFilter,
        _permissionStatus,
        _isSyncing,
        _onboardingFeedback,
        _statusBanner
    ) { values ->
        MetaState(
            query = values[0] as String,
            filter = values[1] as InboxFilter,
            perm = values[2] as BeamPermissionStatus,
            syncing = values[3] as Boolean,
            feedback = values[4] as String?,
            banner = values[5] as String?
        )
    }

    val uiState: StateFlow<InboxUiState> = combine(
        repository.observeConversations(),
        repository.observeIntegrationConfigs(),
        repository.onboardingDismissed,
        metaFlow
    ) { conversations, configs, dismissed, meta ->
        val filteredByProtocol = when (meta.filter) {
            InboxFilter.ALL -> conversations
            InboxFilter.SMS_MMS -> conversations.filter {
                it.channelType == ChannelType.SMS || it.channelType == ChannelType.MMS
            }
            InboxFilter.RCS -> conversations.filter { it.channelType == ChannelType.RCS }
            InboxFilter.EMAIL -> conversations.filter { it.channelType == ChannelType.EMAIL }
            InboxFilter.DISCORD -> conversations.filter { it.channelType == ChannelType.DISCORD }
            InboxFilter.MESSENGER -> conversations.filter { it.channelType == ChannelType.MESSENGER }
        }
        val cleanQuery = meta.query.trim().lowercase()
        val finalFiltered = if (cleanQuery.isEmpty()) {
            filteredByProtocol
        } else {
            filteredByProtocol.filter { conv ->
                conv.title.lowercase().contains(cleanQuery) ||
                    conv.subject.lowercase().contains(cleanQuery) ||
                    conv.lastMessagePreview.lowercase().contains(cleanQuery) ||
                    conv.recipients.any {
                        it.name.lowercase().contains(cleanQuery) ||
                            it.address.lowercase().contains(cleanQuery)
                    }
            }
        }

        val emailOn = configs.any { it.channelKey == ChannelType.EMAIL.name && it.isEnabled }
        val discordOn = configs.any { it.channelKey == ChannelType.DISCORD.name && it.isEnabled }
        val messengerOn = configs.any { it.channelKey == ChannelType.MESSENGER.name && it.isEnabled }
        val anyLinked = meta.perm.isDefaultSmsApp || emailOn || discordOn || messengerOn

        InboxUiState(
            conversations = finalFiltered,
            allCount = conversations.size,
            selectedFilter = meta.filter,
            searchQuery = meta.query,
            activeBridgesCount = configs.count { it.isEnabled } + if (meta.perm.isDefaultSmsApp) 1 else 0,
            emailLinked = emailOn,
            discordLinked = discordOn,
            messengerLinked = messengerOn,
            permissionStatus = meta.perm,
            shouldShowOnboarding = !dismissed && !anyLinked,
            isSyncing = meta.syncing,
            onboardingFeedback = meta.feedback,
            statusBanner = meta.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InboxUiState(permissionStatus = repository.getPermissionStatus())
    )

    init {
        if (_permissionStatus.value.readContactsGranted) {
            viewModelScope.launch {
                repository.relinkAllContactNames()
            }
        }
    }

    fun refreshPermissionStatus() {
        val status = repository.getPermissionStatus()
        _permissionStatus.value = status
        if (status.readContactsGranted) {
            viewModelScope.launch {
                repository.relinkAllContactNames()
            }
        }
    }

    fun buildDefaultSmsIntent(): Intent = repository.buildDefaultSmsIntent()

    fun dismissOnboarding() {
        viewModelScope.launch {
            repository.setOnboardingDismissed(true)
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun syncAllSignals() {
        viewModelScope.launch {
            _isSyncing.value = true
            var totalImported = 0
            val notes = mutableListOf<String>()

            if (repository.getPermissionStatus().readSmsGranted) {
                repository.syncDeviceSmsInbox().onSuccess { count ->
                    totalImported += count
                    if (count > 0) notes.add("$count SMS")
                }
            }
            if (uiState.value.emailLinked) {
                repository.syncEmailInbox().onSuccess { count ->
                    totalImported += count
                    if (count > 0) notes.add("$count Email")
                }
            }
            if (uiState.value.messengerLinked) {
                repository.syncMessengerInbox().onSuccess { count ->
                    totalImported += count
                    if (count > 0) notes.add("$count Messenger")
                }
            }

            _isSyncing.value = false
            _statusBanner.value = if (totalImported > 0) {
                "Synced ${notes.joinToString(", ")}"
            } else {
                "Signal grid up to date"
            }
        }
    }

    fun quickLinkEmail(config: EmailBridgeConfig) {
        viewModelScope.launch {
            repository.saveAndVerifyEmailConfig(config).fold(
                onSuccess = { _onboardingFeedback.value = it },
                onFailure = { _onboardingFeedback.value = it.message ?: "Email verification failed" }
            )
        }
    }

    fun quickLinkDiscordWebhook(url: String) {
        viewModelScope.launch {
            repository.saveAndVerifyDiscordConfig(url, "", "").fold(
                onSuccess = { _onboardingFeedback.value = it },
                onFailure = { _onboardingFeedback.value = it.message ?: "Discord verification failed" }
            )
        }
    }

    fun quickSaveMessengerHandle(handle: String) {
        viewModelScope.launch {
            repository.saveAndVerifyMessengerConfig("", "", handle).fold(
                onSuccess = { _onboardingFeedback.value = it },
                onFailure = { _onboardingFeedback.value = it.message ?: "Messenger save failed" }
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelected(filter: InboxFilter) {
        _selectedFilter.value = filter
    }

    fun resolveContactFromUri(uri: Uri): RecipientInfo? {
        val resolved = repository.resolveContactFromUri(uri)
        if (resolved != null) {
            viewModelScope.launch {
                repository.saveContactLink(resolved)
            }
        }
        return resolved
    }

    fun createConversation(
        title: String,
        channelType: ChannelType,
        recipients: List<RecipientInfo>,
        externalTargetId: String,
        subject: String,
        rcsEnabled: Boolean,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val created = repository.createConversation(
                title = title,
                channelType = channelType,
                recipients = recipients,
                externalTargetId = externalTargetId,
                subject = subject,
                rcsEnabled = rcsEnabled
            )
            onCreated(created.id)
        }
    }

    fun togglePin(conversation: ConversationEntity) {
        viewModelScope.launch {
            repository.togglePinConversation(conversation.id, conversation.isPinned)
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            repository.deleteConversation(conversationId)
        }
    }

    class Factory(private val repository: BeamRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InboxViewModel(repository) as T
        }
    }
}
