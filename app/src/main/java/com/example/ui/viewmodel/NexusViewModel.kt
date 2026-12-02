package com.example.ui.viewmodel

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.dispatch.BeamPermissionStatus
import com.example.data.dispatch.CustomToneHelper
import com.example.data.dispatch.DiscoveredAudioApp
import com.example.data.local.IntegrationConfigEntity
import com.example.data.repository.BeamRepository
import com.example.model.BeamAccentPreset
import com.example.model.BeamColorTheme
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamNotificationStyle
import com.example.model.BeamShapeStyle
import com.example.model.BeamToneStyle
import com.example.model.BeamUiDensity
import com.example.model.BeamWallpaperPreset
import com.example.model.CarrierRcsDiagnostics
import com.example.model.ChannelType
import com.example.model.EmailBridgeConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NexusUiState(
    val configs: Map<String, IntegrationConfigEntity> = emptyMap(),
    val carrierDiagnostics: CarrierRcsDiagnostics = CarrierRcsDiagnostics(
        hasTelephony = false,
        isDefaultSmsApp = false,
        defaultSmsPackage = null,
        carrierName = "Unavailable",
        rcsCarrierSupported = false,
        isGoogleMessagesInstalled = false,
        isDiscordAppInstalled = false,
        isMessengerAppInstalled = false
    ),
    val permissionStatus: BeamPermissionStatus = BeamPermissionStatus(
        notificationsGranted = false,
        sendSmsGranted = false,
        readSmsGranted = false,
        receiveSmsGranted = false,
        receiveMmsGranted = false,
        readPhoneStateGranted = false,
        isDefaultSmsApp = false
    ),
    val soundEffectsEnabled: Boolean = true,
    val routeRcsViaGoogleMessages: Boolean = false,
    val customization: BeamCustomizationConfig = BeamCustomizationConfig(),
    val discoveredAudioApps: List<DiscoveredAudioApp> = emptyList(),
    val isImportingTone: Boolean = false,
    val isVerifyingEmail: Boolean = false,
    val isVerifyingDiscord: Boolean = false,
    val isVerifyingMessenger: Boolean = false,
    val statusBanner: String? = null
)

class NexusViewModel(
    private val repository: BeamRepository
) : ViewModel() {

    private val _diagnostics = MutableStateFlow(repository.getCarrierRcsDiagnostics())
    private val _permissions = MutableStateFlow(repository.getPermissionStatus())
    private val _discoveredAudioApps = MutableStateFlow(repository.discoverAudioPickerApps())
    private val _importingTone = MutableStateFlow(false)
    private val _verifyingEmail = MutableStateFlow(false)
    private val _verifyingDiscord = MutableStateFlow(false)
    private val _verifyingMessenger = MutableStateFlow(false)
    private val _statusBanner = MutableStateFlow<String?>(null)

    private val prefFlags = combine(
        repository.soundEffectsEnabled,
        repository.routeRcsViaGoogleMessages,
        repository.customizationConfig
    ) { soundOn, rcsGoogle, custom ->
        Triple(soundOn, rcsGoogle, custom)
    }

    private val busyFlags = combine(
        _verifyingEmail,
        _verifyingDiscord,
        _verifyingMessenger,
        _importingTone,
        _statusBanner
    ) { values ->
        BusyState(
            email = values[0] as Boolean,
            discord = values[1] as Boolean,
            messenger = values[2] as Boolean,
            importingTone = values[3] as Boolean,
            banner = values[4] as String?
        )
    }

    private data class BusyState(
        val email: Boolean,
        val discord: Boolean,
        val messenger: Boolean,
        val importingTone: Boolean,
        val banner: String?
    )

    private val systemState = combine(
        _diagnostics,
        _permissions,
        _discoveredAudioApps
    ) { diag, perm, audioApps ->
        Triple(diag, perm, audioApps)
    }

    val uiState: StateFlow<NexusUiState> = combine(
        repository.observeIntegrationConfigs(),
        prefFlags,
        systemState,
        busyFlags
    ) { configs, prefs, sys, busy ->
        NexusUiState(
            configs = configs.associateBy { it.channelKey },
            carrierDiagnostics = sys.first,
            permissionStatus = sys.second,
            soundEffectsEnabled = prefs.first,
            routeRcsViaGoogleMessages = prefs.second,
            customization = prefs.third,
            discoveredAudioApps = sys.third,
            isImportingTone = busy.importingTone,
            isVerifyingEmail = busy.email,
            isVerifyingDiscord = busy.discord,
            isVerifyingMessenger = busy.messenger,
            statusBanner = busy.banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NexusUiState(
            carrierDiagnostics = repository.getCarrierRcsDiagnostics(),
            permissionStatus = repository.getPermissionStatus(),
            discoveredAudioApps = repository.discoverAudioPickerApps()
        )
    )

    fun refreshDiagnostics() {
        _diagnostics.value = repository.getCarrierRcsDiagnostics()
        val perm = repository.getPermissionStatus()
        _permissions.value = perm
        refreshAudioPickerApps()
        if (perm.readContactsGranted) {
            viewModelScope.launch {
                repository.relinkAllContactNames()
            }
        }
    }

    fun refreshAudioPickerApps() {
        _discoveredAudioApps.value = repository.discoverAudioPickerApps(
            uiState.value.customization.sknPackageName
        )
    }

    fun buildDefaultSmsIntent(): Intent = repository.buildDefaultSmsIntent()

    fun setRouteRcsViaGoogleMessages(enabled: Boolean) {
        viewModelScope.launch {
            repository.setRouteRcsViaGoogleMessages(enabled)
            _statusBanner.value = if (enabled) {
                "RCS payloads will hand off to Google Messages"
            } else {
                "RCS stays inside BEAM using carrier SMS / native MMS"
            }
        }
    }

    fun setColorTheme(theme: BeamColorTheme) {
        viewModelScope.launch {
            repository.setColorTheme(theme, syncRecommendedAccent = true)
            _statusBanner.value = "Color theme applied: ${theme.label}"
        }
    }

    fun setAccentPreset(preset: BeamAccentPreset) {
        viewModelScope.launch { repository.setAccentPreset(preset) }
    }

    fun setShapeStyle(style: BeamShapeStyle) {
        viewModelScope.launch { repository.setShapeStyle(style) }
    }

    fun setUiDensity(density: BeamUiDensity) {
        viewModelScope.launch { repository.setUiDensity(density) }
    }

    fun setShowHudGrid(show: Boolean) {
        viewModelScope.launch { repository.setShowHudGrid(show) }
    }

    fun setChannelWallpaperPreset(channel: ChannelType, preset: BeamWallpaperPreset) {
        viewModelScope.launch {
            repository.setChannelWallpaperPreset(channel, preset)
            _statusBanner.value = "${channel.protocolTag} wallpaper set to ${preset.label}"
        }
    }

    fun setChannelWallpaperFromUri(channel: ChannelType, uri: Uri) {
        viewModelScope.launch {
            repository.setChannelWallpaperFromUri(channel, uri).fold(
                onSuccess = {
                    _statusBanner.value = "Custom photo wallpaper saved for ${channel.protocolTag}"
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
            _statusBanner.value = "${channel.protocolTag} wallpaper reset to Theme HUD"
        }
    }

    fun setToneStyle(style: BeamToneStyle) {
        viewModelScope.launch {
            repository.setToneStyle(style)
            if (style != BeamToneStyle.SILENT) {
                repository.playReceiveSound()
            }
            _statusBanner.value = "Notification & UI tone: ${style.label}"
        }
    }

    fun setNotificationStyle(style: BeamNotificationStyle) {
        viewModelScope.launch {
            repository.setNotificationStyle(style)
            _statusBanner.value = "Notification style: ${style.label}"
        }
    }

    fun setNotificationVibrate(enabled: Boolean) {
        viewModelScope.launch { repository.setNotificationVibrate(enabled) }
    }

    fun setNotificationQuickReplyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setNotificationQuickReplyEnabled(enabled)
            _statusBanner.value = if (enabled) {
                "Inline Quick Reply enabled on notifications"
            } else {
                "Inline Quick Reply hidden from notifications"
            }
        }
    }

    fun setNotificationRingtone(uri: String?, title: String) {
        viewModelScope.launch {
            repository.stopCustomTonePreview()
            repository.setNotificationRingtone(uri, title)
            _statusBanner.value = if (uri.isNullOrBlank()) {
                "Notification alert set to BEAM Synth Chimes"
            } else {
                "Notification alert sound: $title"
            }
        }
    }

    fun importNotificationToneFromUri(uri: Uri, sourceLabel: String? = null) {
        viewModelScope.launch {
            _importingTone.value = true
            val result = repository.importCustomNotificationTone(uri)
            _importingTone.value = false
            result.fold(
                onSuccess = { imported ->
                    repository.previewCustomNotificationTone(imported.uriString)
                    val fromTag = sourceLabel?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                    _statusBanner.value = "Custom alert tone active$fromTag: ${imported.title}"
                },
                onFailure = { err ->
                    repository.playErrorSound()
                    _statusBanner.value = err.message ?: "Could not import selected audio tone"
                }
            )
        }
    }

    fun previewActiveCustomTone() {
        val activeUri = uiState.value.customization.notificationRingtoneUri
        if (activeUri.isNullOrBlank()) {
            repository.playReceiveSound()
            return
        }
        repository.previewCustomNotificationTone(activeUri).onFailure { err ->
            repository.playErrorSound()
            _statusBanner.value = err.message ?: "Could not preview custom audio tone"
        }
    }

    fun setSknPackageName(packageName: String?) {
        viewModelScope.launch {
            val clean = packageName?.trim()?.takeIf { it.isNotBlank() }
            repository.setSknPackageName(clean)
            _discoveredAudioApps.value = repository.discoverAudioPickerApps(clean)
            _statusBanner.value = if (clean == null) {
                "SKN package link cleared"
            } else {
                "SKN package linked: $clean"
            }
        }
    }

    fun buildSknLaunchIntent(packageName: String): Intent? =
        repository.buildSknLaunchIntent(packageName)

    fun copySknIntegrationSpec() {
        val copied = repository.copyTextToClipboard(
            label = "BEAM SKN Tone Contract",
            text = CustomToneHelper.sknDirectIntegrationSpec()
        )
        _statusBanner.value = if (copied) {
            "Copied SKN direct intent spec to clipboard"
        } else {
            "Could not access clipboard"
        }
    }

    fun postStatusBanner(message: String) {
        if (message.isNotBlank()) {
            _statusBanner.value = message
        }
    }

    fun setSignatureEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSignatureEnabled(enabled)
            _statusBanner.value = if (enabled) {
                "Outgoing message signature enabled"
            } else {
                "Outgoing message signature disabled"
            }
        }
    }

    fun setSignatureText(text: String) {
        viewModelScope.launch {
            repository.setSignatureText(text)
        }
    }

    fun triggerTestNotification() {
        val posted = repository.triggerTestNotification()
        if (posted) {
            if (com.example.worker.BeamNotificationHelper.shouldPlaySynthOnIncomingNotification()) {
                repository.playReceiveSound()
            }
            val quickReplyHint = if (uiState.value.customization.notificationQuickReplyEnabled) {
                " — pull down to test Quick Reply"
            } else {
                ""
            }
            _statusBanner.value = "Test notification dispatched$quickReplyHint"
        } else {
            repository.playErrorSound()
            _statusBanner.value = "Grant Notification permission under Bridges first"
        }
    }

    fun syncDeviceSms() {
        viewModelScope.launch {
            repository.syncDeviceSmsInbox().fold(
                onSuccess = { count ->
                    _statusBanner.value = if (count > 0) {
                        "Imported $count SMS message(s) from device inbox"
                    } else {
                        "Device SMS inbox already synced"
                    }
                },
                onFailure = { err ->
                    _statusBanner.value = err.message ?: "SMS sync failed"
                }
            )
        }
    }

    fun openGoogleMessages() {
        repository.openGoogleMessages().onFailure { err ->
            repository.playErrorSound()
            _statusBanner.value = err.message ?: "Google Messages is not installed"
        }
    }

    fun openDefaultAppsSettings() {
        repository.openDefaultAppsSettings().onFailure {
            repository.playErrorSound()
            _statusBanner.value = "Could not open Android Default Apps settings"
        }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSoundEffectsEnabled(enabled)
            if (enabled) repository.playSendSound()
        }
    }

    fun testSound(kind: String) {
        when (kind) {
            "send" -> repository.playSendSound()
            "receive" -> repository.playReceiveSound()
            "error" -> repository.playErrorSound()
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun saveAndVerifyEmail(config: EmailBridgeConfig) {
        viewModelScope.launch {
            _verifyingEmail.value = true
            val res = repository.saveAndVerifyEmailConfig(config)
            _verifyingEmail.value = false
            res.fold(
                onSuccess = { _statusBanner.value = it },
                onFailure = { _statusBanner.value = it.message ?: "Email verification failed" }
            )
        }
    }

    fun syncEmailInbox() {
        viewModelScope.launch {
            _verifyingEmail.value = true
            val res = repository.syncEmailInbox()
            _verifyingEmail.value = false
            res.fold(
                onSuccess = { count ->
                    _statusBanner.value = if (count > 0) {
                        "Synced $count email(s) from IMAP inbox"
                    } else {
                        "Email inbox is up to date"
                    }
                },
                onFailure = { err ->
                    _statusBanner.value = err.message ?: "IMAP sync failed"
                }
            )
        }
    }

    fun saveAndVerifyDiscord(webhookUrl: String, botToken: String, channelId: String) {
        viewModelScope.launch {
            _verifyingDiscord.value = true
            val res = repository.saveAndVerifyDiscordConfig(webhookUrl, botToken, channelId)
            _verifyingDiscord.value = false
            res.fold(
                onSuccess = { _statusBanner.value = it },
                onFailure = { _statusBanner.value = it.message ?: "Discord verification failed" }
            )
        }
    }

    fun saveAndVerifyMessenger(pageToken: String, defaultPsid: String, meHandle: String) {
        viewModelScope.launch {
            _verifyingMessenger.value = true
            val res = repository.saveAndVerifyMessengerConfig(pageToken, defaultPsid, meHandle)
            _verifyingMessenger.value = false
            res.fold(
                onSuccess = { _statusBanner.value = it },
                onFailure = { _statusBanner.value = it.message ?: "Messenger setup failed" }
            )
        }
    }

    fun syncMessengerInbox() {
        viewModelScope.launch {
            _verifyingMessenger.value = true
            val res = repository.syncMessengerInbox()
            _verifyingMessenger.value = false
            res.fold(
                onSuccess = { count ->
                    _statusBanner.value = if (count > 0) {
                        "Synced $count Messenger message(s)"
                    } else {
                        "Messenger inbox up to date"
                    }
                },
                onFailure = { err ->
                    _statusBanner.value = err.message ?: "Messenger sync failed"
                }
            )
        }
    }

    fun disconnect(channelType: ChannelType) {
        viewModelScope.launch {
            repository.disconnectIntegration(channelType)
            _statusBanner.value = "${channelType.displayName} bridge disconnected"
        }
    }

    override fun onCleared() {
        super.onCleared()
        repository.stopCustomTonePreview()
    }

    class Factory(private val repository: BeamRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return NexusViewModel(repository) as T
        }
    }
}
