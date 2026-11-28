package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.ConversationEntity
import com.example.data.local.IntegrationConfigEntity
import com.example.data.local.MessageEntity
import com.example.data.repository.BeamRepository
import com.example.model.AttachmentItem
import com.example.model.BeamWallpaperPreset
import com.example.model.ChannelType
import com.example.model.RecipientInfo
import com.example.ui.components.EmojiEmoticonCatalog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatUiState(
    val conversation: ConversationEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val integrations: Map<String, IntegrationConfigEntity> = emptyMap(),
    val draftText: String = "",
    val draftSubject: String = "",
    val pendingAttachments: List<AttachmentItem> = emptyList(),
    val isBusy: Boolean = false,
    val statusBanner: String? = null
)

class ChatViewModel(
    private val repository: BeamRepository,
    private val conversationId: String,
    initialDraftBody: String? = null
) : ViewModel() {

    private val _draftText = MutableStateFlow(initialDraftBody.orEmpty())
    private val _draftSubject = MutableStateFlow("")
    private val _subjectInitialized = MutableStateFlow(false)
    private val _pendingAttachments = MutableStateFlow<List<AttachmentItem>>(emptyList())
    private val _isBusy = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private data class ComposerState(
        val draft: String,
        val subject: String,
        val attachments: List<AttachmentItem>,
        val busy: Boolean,
        val banner: String?
    )

    private val composerState = combine(
        _draftText,
        _draftSubject,
        _pendingAttachments,
        _isBusy,
        _statusBanner
    ) { draft, subject, attachments, busy, banner ->
        ComposerState(draft, subject, attachments, busy, banner)
    }

    val uiState: StateFlow<ChatUiState> = combine(
        repository.observeConversation(conversationId),
        repository.observeMessages(conversationId),
        repository.observeIntegrationConfigs(),
        composerState
    ) { conv, msgs, configs, composer ->
        if (conv != null && !_subjectInitialized.value && conv.subject.isNotBlank()) {
            _draftSubject.value = conv.subject
            _subjectInitialized.value = true
        }
        ChatUiState(
            conversation = conv,
            messages = msgs,
            integrations = configs.associateBy { it.channelKey },
            draftText = composer.draft,
            draftSubject = composer.subject,
            pendingAttachments = composer.attachments,
            isBusy = composer.busy,
            statusBanner = composer.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChatUiState(draftText = initialDraftBody.orEmpty())
    )

    init {
        viewModelScope.launch {
            repository.markConversationRead(conversationId)
        }
    }

    fun onDraftChanged(text: String) {
        _draftText.value = text
    }

    fun insertIntoDraft(token: String) {
        val current = _draftText.value
        val needsLeadingSpace = token.length > 2 &&
            token.all { it.code < 0x1F000 } &&
            current.isNotEmpty() &&
            !current.last().isWhitespace()
        _draftText.value = if (needsLeadingSpace) "$current $token" else "$current$token"
    }

    fun backspaceDraft() {
        _draftText.value = EmojiEmoticonCatalog.backspaceLastToken(_draftText.value)
    }

    fun setChannelWallpaperPreset(channel: ChannelType, preset: BeamWallpaperPreset) {
        viewModelScope.launch {
            repository.setChannelWallpaperPreset(channel, preset)
            _statusBanner.value = "${channel.protocolTag} wallpaper: ${preset.label}"
        }
    }

    fun setChannelWallpaperFromUri(channel: ChannelType, uri: Uri) {
        viewModelScope.launch {
            repository.setChannelWallpaperFromUri(channel, uri).fold(
                onSuccess = {
                    _statusBanner.value = "Custom photo wallpaper applied to ${channel.protocolTag}"
                },
                onFailure = { err ->
                    repository.playErrorSound()
                    _statusBanner.value = err.message ?: "Could not load wallpaper image"
                }
            )
        }
    }

    fun setChannelWallpaperDim(channel: ChannelType, dimAlpha: Float) {
        viewModelScope.launch {
            repository.setChannelWallpaperDim(channel, dimAlpha)
        }
    }

    fun resetChannelWallpaper(channel: ChannelType) {
        viewModelScope.launch {
            repository.resetChannelWallpaper(channel)
            _statusBanner.value = "${channel.protocolTag} wallpaper reset to default"
        }
    }

    fun onSubjectChanged(subject: String) {
        _subjectInitialized.value = true
        _draftSubject.value = subject
        viewModelScope.launch {
            repository.updateConversationSubject(conversationId, subject)
        }
    }

    fun addAttachmentsFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val resolved = uris.map { repository.resolveAttachmentFromUri(it) }
            val existingUris = _pendingAttachments.value.map { it.uriString }.toSet()
            _pendingAttachments.value = _pendingAttachments.value +
                resolved.filterNot { it.uriString in existingUris }
        }
    }

    fun removeAttachment(uriString: String) {
        _pendingAttachments.value = _pendingAttachments.value.filterNot { it.uriString == uriString }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun switchChannel(channelType: ChannelType) {
        viewModelScope.launch {
            repository.updateConversationChannel(conversationId, channelType)
            _statusBanner.value = "Active protocol switched to ${channelType.protocolTag}"
        }
    }

    fun resolveContact(uri: Uri): RecipientInfo? {
        val resolved = repository.resolveContactFromUri(uri)
        if (resolved != null) {
            viewModelScope.launch {
                repository.saveContactLink(resolved)
            }
        }
        return resolved
    }

    fun linkContactName(address: String, displayName: String) {
        val cleanAddr = address.trim()
        val cleanName = displayName.trim()
        if (cleanAddr.isEmpty() || cleanName.isEmpty()) return
        viewModelScope.launch {
            repository.saveContactLink(RecipientInfo(name = cleanName, address = cleanAddr))
            _statusBanner.value = "Linked $cleanName to $cleanAddr"
        }
    }

    fun updateRecipients(recipients: List<RecipientInfo>) {
        viewModelScope.launch {
            repository.updateConversationRecipients(conversationId, recipients)
            _statusBanner.value = "Updated recipients (${recipients.size})"
        }
    }

    fun sendNow() {
        val body = _draftText.value
        val attachments = _pendingAttachments.value
        if (body.isBlank() && attachments.isEmpty()) {
            repository.playErrorSound()
            _statusBanner.value = "Enter a message or attach a file first."
            return
        }

        viewModelScope.launch {
            val conv = uiState.value.conversation ?: repository.getConversationById(conversationId)
            if (conv == null) {
                repository.playErrorSound()
                _statusBanner.value = "Channel is still initializing — try again."
                return@launch
            }
            _isBusy.value = true
            val result = repository.sendMessage(
                conversation = conv,
                body = body,
                attachments = attachments,
                subjectOverride = _draftSubject.value
            )
            _isBusy.value = false
            result.fold(
                onSuccess = { outcome ->
                    _draftText.value = ""
                    _pendingAttachments.value = emptyList()
                    _statusBanner.value = outcome.statusText
                },
                onFailure = { err ->
                    _statusBanner.value = err.message ?: "Transmission fault"
                }
            )
        }
    }

    fun retryMessage(message: MessageEntity) {
        viewModelScope.launch {
            val conv = uiState.value.conversation ?: repository.getConversationById(conversationId) ?: return@launch
            _isBusy.value = true
            val result = repository.retryFailedMessage(conv, message)
            _isBusy.value = false
            result.fold(
                onSuccess = { outcome -> _statusBanner.value = outcome.statusText },
                onFailure = { err -> _statusBanner.value = err.message ?: "Retry failed" }
            )
        }
    }

    fun scheduleBeam(scheduledAtMillis: Long) {
        val conv = uiState.value.conversation ?: return
        val body = _draftText.value
        val attachments = _pendingAttachments.value
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.scheduleMessage(
                conversation = conv,
                body = body,
                attachments = attachments,
                scheduledAtMillis = scheduledAtMillis,
                subject = _draftSubject.value
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _draftText.value = ""
                    _pendingAttachments.value = emptyList()
                    _statusBanner.value = "Beam armed in Scheduled Queue"
                },
                onFailure = { err ->
                    _statusBanner.value = err.message ?: "Could not schedule beam"
                }
            )
        }
    }

    fun syncActiveChannel() {
        val conv = uiState.value.conversation ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = when (conv.channelType) {
                ChannelType.DISCORD -> repository.syncDiscordChannelIntoConversation(conversationId)
                ChannelType.EMAIL -> repository.syncEmailInbox()
                ChannelType.MESSENGER -> repository.syncMessengerInbox()
                ChannelType.SMS, ChannelType.MMS, ChannelType.RCS -> repository.syncDeviceSmsInbox()
            }
            _isBusy.value = false
            res.fold(
                onSuccess = { count ->
                    _statusBanner.value = if (count > 0) {
                        "Synced $count new ${conv.channelType.displayName} message(s)"
                    } else {
                        "${conv.channelType.displayName} thread is up to date"
                    }
                },
                onFailure = { err ->
                    _statusBanner.value = err.message ?: "${conv.channelType.displayName} sync failed"
                }
            )
        }
    }

    fun openAttachment(item: AttachmentItem) {
        repository.openAttachment(item).onFailure {
            repository.playErrorSound()
            _statusBanner.value = "No viewer available for ${item.displayName}"
        }
    }

    fun toggleReaction(messageId: String, emoji: String) {
        viewModelScope.launch {
            repository.toggleMessageReaction(messageId, emoji).onFailure { err ->
                _statusBanner.value = err.message ?: "Could not update reaction"
            }
        }
    }

    fun copyMessageText(text: String, label: String = "BEAM Message") {
        val clean = text.trim()
        if (clean.isEmpty()) {
            _statusBanner.value = "Nothing to copy"
            return
        }
        val ok = repository.copyTextToClipboard(label, clean)
        _statusBanner.value = if (ok) "Copied to clipboard" else "Could not access clipboard"
    }

    fun deleteMessage(messageId: String) {
        viewModelScope.launch {
            repository.deleteMessage(messageId)
            _statusBanner.value = "Message removed"
        }
    }

    fun openDialer(phoneNumber: String) {
        repository.openDialer(phoneNumber).onFailure { err ->
            repository.playErrorSound()
            _statusBanner.value = err.message ?: "Could not open phone dialer"
        }
    }

    fun openSystemContact(displayName: String, address: String) {
        repository.openOrCreateSystemContact(displayName, address).onFailure { err ->
            repository.playErrorSound()
            _statusBanner.value = err.message ?: "Could not open system contacts"
        }
    }

    class Factory(
        private val repository: BeamRepository,
        private val conversationId: String,
        private val initialDraftBody: String? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(repository, conversationId, initialDraftBody) as T
        }
    }
}
