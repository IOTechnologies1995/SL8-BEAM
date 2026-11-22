package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.audio.BeamSoundPlayer
import com.example.data.dispatch.BeamPermissionStatus
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.PermissionHelper
import com.example.data.dispatch.SystemDispatchHelper
import com.example.data.local.BeamDatabase
import com.example.data.local.BeamJson
import com.example.data.local.BeamPreferences
import com.example.data.local.ContactDirectoryHelper
import com.example.data.local.ConversationEntity
import com.example.data.local.IntegrationConfigEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ScheduledMessageEntity
import com.example.data.remote.DiscordBridgeService
import com.example.data.remote.EmailBridgeService
import com.example.data.remote.MessengerBridgeService
import com.example.model.AttachmentItem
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
import com.example.model.ChannelWallpaperConfig
import com.example.model.EmailBridgeConfig
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import com.example.model.ScheduledBeamStatus
import com.example.worker.BeamNotificationHelper
import com.example.worker.ScheduledBeamWorker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

data class DispatchOutcome(
    val statusText: String,
    val message: MessageEntity
)

class BeamRepository(
    private val appContext: Context,
    private val database: BeamDatabase,
    private val preferences: BeamPreferences,
    private val soundPlayer: BeamSoundPlayer,
    private val discordBridge: DiscordBridgeService,
    private val messengerBridge: MessengerBridgeService,
    private val emailBridge: EmailBridgeService
) {
    private val conversationDao = database.conversationDao()
    private val messageDao = database.messageDao()
    private val scheduledDao = database.scheduledMessageDao()
    private val integrationDao = database.integrationConfigDao()
    private val contactLinkDao = database.contactLinkDao()
    private val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }

    val onboardingDismissed: Flow<Boolean> = preferences.onboardingDismissed
    val soundEffectsEnabled: Flow<Boolean> = preferences.soundEffectsEnabled
    val routeRcsViaGoogleMessages: Flow<Boolean> = preferences.routeRcsViaGoogleMessages
    val customizationConfig: Flow<BeamCustomizationConfig> = preferences.customizationConfig

    suspend fun setOnboardingDismissed(dismissed: Boolean) =
        preferences.setOnboardingDismissed(dismissed)

    suspend fun setSoundEffectsEnabled(enabled: Boolean) {
        soundPlayer.isEnabled = enabled
        preferences.setSoundEffectsEnabled(enabled)
    }

    suspend fun setRouteRcsViaGoogleMessages(enabled: Boolean) =
        preferences.setRouteRcsViaGoogleMessages(enabled)

    suspend fun setColorTheme(theme: BeamColorTheme, syncRecommendedAccent: Boolean = true) {
        if (syncRecommendedAccent) {
            BeamNotificationHelper.accentArgb = theme.recommendedAccent.primaryHex.toInt()
        }
        preferences.setColorTheme(theme, syncRecommendedAccent)
    }

    suspend fun setAccentPreset(preset: BeamAccentPreset) {
        BeamNotificationHelper.accentArgb = preset.primaryHex.toInt()
        preferences.setAccentPreset(preset)
    }

    suspend fun setShapeStyle(style: BeamShapeStyle) = preferences.setShapeStyle(style)

    suspend fun setUiDensity(density: BeamUiDensity) = preferences.setUiDensity(density)

    suspend fun setShowHudGrid(show: Boolean) = preferences.setShowHudGrid(show)

    suspend fun setChannelWallpaperPreset(
        channel: ChannelType,
        preset: BeamWallpaperPreset,
        dimAlpha: Float? = null
    ) {
        val existing = preferences.customizationConfig.first().wallpaperFor(channel)
        val updated = ChannelWallpaperConfig(
            preset = preset,
            customImageUri = if (preset == BeamWallpaperPreset.CUSTOM_PHOTO) existing.customImageUri else null,
            dimAlpha = (dimAlpha ?: existing.dimAlpha).coerceIn(0.10f, 0.85f)
        )
        preferences.setChannelWallpaper(channel, updated)
    }

    suspend fun setChannelWallpaperFromUri(
        channel: ChannelType,
        sourceUri: Uri,
        dimAlpha: Float? = null
    ): Result<ChannelWallpaperConfig> = runCatching {
        val savedUri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            SystemDispatchHelper.saveChannelWallpaperImage(appContext, channel, sourceUri)
        } ?: throw IllegalStateException("Could not import wallpaper image.")
        val existing = preferences.customizationConfig.first().wallpaperFor(channel)
        val updated = ChannelWallpaperConfig(
            preset = BeamWallpaperPreset.CUSTOM_PHOTO,
            customImageUri = savedUri,
            dimAlpha = (dimAlpha ?: existing.dimAlpha).coerceIn(0.10f, 0.85f)
        )
        preferences.setChannelWallpaper(channel, updated)
        updated
    }

    suspend fun setChannelWallpaperDim(channel: ChannelType, dimAlpha: Float) {
        val existing = preferences.customizationConfig.first().wallpaperFor(channel)
        preferences.setChannelWallpaper(
            channel,
            existing.copy(dimAlpha = dimAlpha.coerceIn(0.10f, 0.85f))
        )
    }

    suspend fun resetChannelWallpaper(channel: ChannelType) {
        preferences.clearChannelWallpaper(channel)
    }

    suspend fun setToneStyle(style: BeamToneStyle) {
        soundPlayer.toneStyle = style
        soundPlayer.isEnabled = style != BeamToneStyle.SILENT
        preferences.setToneStyle(style)
    }

    suspend fun setNotificationStyle(style: BeamNotificationStyle) {
        BeamNotificationHelper.activeNotificationStyle = style
        preferences.setNotificationStyle(style)
    }

    suspend fun setNotificationVibrate(enabled: Boolean) {
        BeamNotificationHelper.vibrateEnabled = enabled
        preferences.setNotificationVibrate(enabled)
    }

    suspend fun setNotificationQuickReplyEnabled(enabled: Boolean) {
        BeamNotificationHelper.quickReplyEnabled = enabled
        preferences.setNotificationQuickReplyEnabled(enabled)
    }

    suspend fun setNotificationRingtone(uri: String?, title: String) {
        BeamNotificationHelper.customRingtoneUri = uri?.takeIf { it.isNotBlank() }
        BeamNotificationHelper.ensureChannel(appContext)
        preferences.setNotificationRingtone(uri, title)
    }

    fun triggerTestNotification(): Boolean = BeamNotificationHelper.showTestNotification(appContext)

    fun playSendSound() = soundPlayer.playSendSound()
    fun playReceiveSound() = soundPlayer.playReceiveSound()
    fun playErrorSound() = soundPlayer.playErrorSound()

    fun getPermissionStatus(): BeamPermissionStatus =
        PermissionHelper.inspectStatus(appContext)

    fun buildDefaultSmsIntent(): Intent =
        PermissionHelper.buildSetDefaultSmsIntent(appContext)

    fun getCarrierRcsDiagnostics(): CarrierRcsDiagnostics =
        SystemDispatchHelper.inspectCarrierRcs(appContext)

    fun observeConversations(): Flow<List<ConversationEntity>> =
        conversationDao.observeAllConversations()

    fun observeConversation(conversationId: String): Flow<ConversationEntity?> =
        conversationDao.observeConversation(conversationId)

    suspend fun getConversationById(conversationId: String): ConversationEntity? =
        conversationDao.getConversationById(conversationId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        messageDao.observeMessagesForConversation(conversationId)

    fun observeScheduledBeams(): Flow<List<ScheduledMessageEntity>> =
        scheduledDao.observeAllScheduled()

    fun observeIntegrationConfigs(): Flow<List<IntegrationConfigEntity>> =
        integrationDao.observeAllConfigs()

    fun resolveAttachmentFromUri(uri: Uri): AttachmentItem =
        SystemDispatchHelper.resolveAttachment(appContext, uri)

    fun resolveContactFromUri(uri: Uri): RecipientInfo? =
        SystemDispatchHelper.resolveContactFromUri(appContext, uri)

    fun openAttachment(item: AttachmentItem): Result<Unit> =
        SystemDispatchHelper.openAttachment(appContext, item)

    fun openGoogleMessages(): Result<Unit> =
        SystemDispatchHelper.openGoogleMessages(appContext)

    fun openDefaultAppsSettings(): Result<Unit> =
        SystemDispatchHelper.openDefaultAppsSettings(appContext)

    suspend fun saveContactLink(info: RecipientInfo) {
        if (ContactDirectoryHelper.isMeaningfulContactName(info.name, info.address)) {
            ContactDirectoryHelper.rememberContactLink(contactLinkDao, info.address, info.name)
            relinkAllContactNames()
        }
    }

    suspend fun relinkAllContactNames() {
        val conversations = conversationDao.getAllConversationsOnce()
        conversations.forEach { conv ->
            val isCarrierThread = conv.channelType == ChannelType.SMS ||
                conv.channelType == ChannelType.MMS ||
                conv.channelType == ChannelType.RCS
            if (!isCarrierThread) return@forEach

            val currentRecipients = conv.recipients
            if (currentRecipients.isEmpty()) return@forEach

            var recipientsChanged = false
            val resolvedRecipients = currentRecipients.map { rec ->
                val resolvedName = ContactDirectoryHelper.resolveAndCacheContactName(
                    context = appContext,
                    contactLinkDao = contactLinkDao,
                    address = rec.address,
                    preferredName = rec.name
                )
                if (resolvedName != rec.name) {
                    recipientsChanged = true
                    rec.copy(name = resolvedName)
                } else {
                    rec
                }
            }

            if (!conv.isGroup && resolvedRecipients.size == 1) {
                val peer = resolvedRecipients.first()
                val titleNeedsUpgrade = !ContactDirectoryHelper.isMeaningfulContactName(conv.title, peer.address) &&
                    ContactDirectoryHelper.isMeaningfulContactName(peer.name, peer.address)
                if (recipientsChanged || titleNeedsUpgrade) {
                    val newTitle = if (titleNeedsUpgrade) peer.name else conv.title
                    conversationDao.updateTitleAndRecipients(
                        conversationId = conv.id,
                        title = newTitle,
                        recipientsJson = BeamJson.encodeRecipients(resolvedRecipients),
                        isGroup = false
                    )
                    if (ContactDirectoryHelper.isMeaningfulContactName(peer.name, peer.address)) {
                        messageDao.updateIncomingSenderName(conv.id, peer.name)
                    }
                }
            } else if (recipientsChanged) {
                conversationDao.updateRecipients(
                    conversationId = conv.id,
                    recipientsJson = BeamJson.encodeRecipients(resolvedRecipients),
                    isGroup = resolvedRecipients.size > 1
                )
            }
        }
    }

    suspend fun createOrFindExternalConversation(
        channelType: ChannelType,
        recipientAddress: String
    ): String {
        val clean = recipientAddress.trim()
        val key = ContactDirectoryHelper.normalizePhoneKey(clean)
        val existing = conversationDao.getAllConversationsOnce().firstOrNull { conv ->
            !conv.isGroup &&
                conv.channelType == channelType &&
                conv.recipients.any {
                    it.address.equals(clean, ignoreCase = true) ||
                        (key.isNotBlank() && ContactDirectoryHelper.normalizePhoneKey(it.address) == key)
                }
        }
        if (existing != null) return existing.id
        val resolvedName = ContactDirectoryHelper.resolveAndCacheContactName(
            context = appContext,
            contactLinkDao = contactLinkDao,
            address = clean
        )
        val created = createConversation(
            title = resolvedName,
            channelType = channelType,
            recipients = listOf(RecipientInfo(name = resolvedName, address = clean))
        )
        return created.id
    }

    suspend fun createConversation(
        title: String,
        channelType: ChannelType,
        recipients: List<RecipientInfo>,
        externalTargetId: String = "",
        subject: String = "",
        rcsEnabled: Boolean = channelType == ChannelType.RCS
    ): ConversationEntity {
        val resolvedRecipients = recipients.map { rec ->
            val resolvedName = ContactDirectoryHelper.resolveAndCacheContactName(
                context = appContext,
                contactLinkDao = contactLinkDao,
                address = rec.address,
                preferredName = rec.name
            )
            rec.copy(name = resolvedName)
        }

        val isCarrierChannel = channelType == ChannelType.SMS ||
            channelType == ChannelType.MMS ||
            channelType == ChannelType.RCS
        if (isCarrierChannel && resolvedRecipients.size == 1) {
            val single = resolvedRecipients.first()
            val singleKey = ContactDirectoryHelper.normalizePhoneKey(single.address)
            val existingCarrier = conversationDao.getAllConversationsOnce().firstOrNull { conv ->
                !conv.isGroup &&
                    (conv.channelType == ChannelType.SMS ||
                        conv.channelType == ChannelType.MMS ||
                        conv.channelType == ChannelType.RCS) &&
                    conv.recipients.any { ContactDirectoryHelper.normalizePhoneKey(it.address) == singleKey }
            }
            if (existingCarrier != null) {
                val mergedTitle = when {
                    title.isNotBlank() && ContactDirectoryHelper.isMeaningfulContactName(title, single.address) -> title.trim()
                    ContactDirectoryHelper.isMeaningfulContactName(single.name, single.address) -> single.name
                    ContactDirectoryHelper.isMeaningfulContactName(existingCarrier.title, single.address) -> existingCarrier.title
                    else -> single.address
                }
                val mergedRecipients = listOf(single.copy(name = mergedTitle))
                if (ContactDirectoryHelper.isMeaningfulContactName(mergedTitle, single.address)) {
                    ContactDirectoryHelper.rememberContactLink(contactLinkDao, single.address, mergedTitle)
                }
                val updated = existingCarrier.copy(
                    title = mergedTitle,
                    channelType = channelType,
                    recipientsJson = BeamJson.encodeRecipients(mergedRecipients),
                    rcsCapabilitiesActive = rcsEnabled || existingCarrier.rcsCapabilitiesActive || channelType == ChannelType.RCS
                )
                conversationDao.upsertConversation(updated)
                if (ContactDirectoryHelper.isMeaningfulContactName(mergedTitle, single.address)) {
                    messageDao.updateIncomingSenderName(existingCarrier.id, mergedTitle)
                }
                return updated
            }
        }

        val cleanTitle = title.trim().ifBlank {
            when {
                resolvedRecipients.size > 1 -> resolvedRecipients.joinToString(", ") { it.name.ifBlank { it.address } }
                resolvedRecipients.size == 1 -> resolvedRecipients.first().let { it.name.ifBlank { it.address } }
                externalTargetId.isNotBlank() -> externalTargetId
                else -> "${channelType.displayName} Channel"
            }
        }
        val entity = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            isGroup = resolvedRecipients.size > 1,
            channelType = channelType,
            recipientsJson = BeamJson.encodeRecipients(resolvedRecipients),
            externalTargetId = externalTargetId.trim(),
            subject = subject.trim(),
            lastMessagePreview = "Channel initialized • ${channelType.protocolTag}",
            lastMessageTimestamp = System.currentTimeMillis(),
            unreadCount = 0,
            isPinned = false,
            rcsCapabilitiesActive = rcsEnabled
        )
        conversationDao.upsertConversation(entity)
        return entity
    }

    suspend fun updateConversationChannel(conversationId: String, channelType: ChannelType) {
        conversationDao.updateChannelType(conversationId, channelType)
    }

    suspend fun updateConversationSubject(conversationId: String, subject: String) {
        conversationDao.updateSubject(conversationId, subject.trim())
    }

    suspend fun updateConversationRecipients(conversationId: String, recipients: List<RecipientInfo>) {
        val resolvedRecipients = recipients.map { rec ->
            val resolvedName = ContactDirectoryHelper.resolveAndCacheContactName(
                context = appContext,
                contactLinkDao = contactLinkDao,
                address = rec.address,
                preferredName = rec.name
            )
            rec.copy(name = resolvedName)
        }
        val existing = conversationDao.getConversationById(conversationId)
        val isGroup = resolvedRecipients.size > 1
        val newTitle = when {
            resolvedRecipients.size == 1 -> {
                val single = resolvedRecipients.first()
                if (ContactDirectoryHelper.isMeaningfulContactName(single.name, single.address)) {
                    single.name
                } else {
                    existing?.title?.takeIf { it.isNotBlank() } ?: single.address
                }
            }
            resolvedRecipients.size > 1 && existing != null &&
                (existing.recipients.none { ContactDirectoryHelper.isMeaningfulContactName(existing.title, it.address) } ||
                    existing.title.contains(",")) -> {
                resolvedRecipients.joinToString(", ") { it.name.ifBlank { it.address } }
            }
            else -> existing?.title.orEmpty()
        }

        if (newTitle.isNotBlank()) {
            conversationDao.updateTitleAndRecipients(
                conversationId = conversationId,
                title = newTitle,
                recipientsJson = BeamJson.encodeRecipients(resolvedRecipients),
                isGroup = isGroup
            )
        } else {
            conversationDao.updateRecipients(
                conversationId = conversationId,
                recipientsJson = BeamJson.encodeRecipients(resolvedRecipients),
                isGroup = isGroup
            )
        }

        if (!isGroup && resolvedRecipients.size == 1) {
            val single = resolvedRecipients.first()
            if (ContactDirectoryHelper.isMeaningfulContactName(single.name, single.address)) {
                messageDao.updateIncomingSenderName(conversationId, single.name)
            }
        }
    }

    suspend fun togglePinConversation(conversationId: String, currentPinned: Boolean) {
        conversationDao.setPinned(conversationId, !currentPinned)
    }

    suspend fun markConversationRead(conversationId: String) {
        conversationDao.markAsRead(conversationId)
    }

    suspend fun deleteConversation(conversationId: String) {
        conversationDao.deleteConversation(conversationId)
    }

    suspend fun sendMessage(
        conversation: ConversationEntity,
        body: String,
        attachments: List<AttachmentItem>,
        subjectOverride: String? = null,
        overrideChannel: ChannelType = conversation.channelType
    ): Result<DispatchOutcome> {
        val trimmedBody = body.trim()
        if (trimmedBody.isEmpty() && attachments.isEmpty()) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalArgumentException("Message body or attachment required."))
        }

        val effectiveChannel = if (overrideChannel == ChannelType.SMS && attachments.isNotEmpty()) {
            ChannelType.MMS
        } else {
            overrideChannel
        }

        val now = System.currentTimeMillis()
        val messageId = UUID.randomUUID().toString()
        val effectiveSubject = (subjectOverride ?: conversation.subject).trim().ifBlank { "BEAM Transmission" }
        val preview = if (effectiveChannel == ChannelType.EMAIL) {
            "[$effectiveSubject] ${trimmedBody.ifBlank { "${attachments.size} attachment(s)" }}"
        } else {
            trimmedBody.ifBlank { "${attachments.size} attachment${if (attachments.size > 1) "s" else ""}" }
        }

        val carrierRecipients = conversation.recipients.ifEmpty {
            conversation.externalTargetId.trim().takeIf { it.isNotBlank() }?.let {
                listOf(RecipientInfo(it, it))
            }.orEmpty()
        }

        val result: Result<DispatchOutcome> = when (effectiveChannel) {
            ChannelType.SMS -> {
                val pendingMsg = MessageEntity(
                    id = messageId,
                    conversationId = conversation.id,
                    senderName = "You",
                    isFromMe = true,
                    body = trimmedBody,
                    channelType = ChannelType.SMS,
                    attachmentsJson = "[]",
                    timestamp = now,
                    status = MessageDeliveryStatus.SENDING
                )
                messageDao.insertMessage(pendingMsg)

                val directRes = DirectSmsDispatcher.sendDirectSms(
                    context = appContext,
                    messageId = messageId,
                    recipients = carrierRecipients,
                    body = trimmedBody
                )
                if (directRes.isSuccess) {
                    conversationDao.updateLastMessage(conversation.id, preview, now)
                    Result.success(DispatchOutcome(directRes.getOrThrow(), pendingMsg))
                } else {
                    val reason = directRes.exceptionOrNull()?.message ?: "SMS dispatch failed"
                    messageDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, reason)
                    Result.failure(directRes.exceptionOrNull() ?: IllegalStateException(reason))
                }
            }

            ChannelType.MMS -> {
                val pendingMsg = MessageEntity(
                    id = messageId,
                    conversationId = conversation.id,
                    senderName = "You",
                    isFromMe = true,
                    body = trimmedBody,
                    channelType = ChannelType.MMS,
                    attachmentsJson = BeamJson.encodeAttachments(attachments),
                    timestamp = now,
                    status = MessageDeliveryStatus.SENDING
                )
                messageDao.insertMessage(pendingMsg)

                val mmsRes = DirectSmsDispatcher.sendDirectMmsOrFallback(
                    context = appContext,
                    messageId = messageId,
                    channelType = ChannelType.MMS,
                    recipients = carrierRecipients,
                    body = trimmedBody,
                    attachments = attachments
                )
                if (mmsRes.isSuccess) {
                    val statusMsg = mmsRes.getOrThrow()
                    conversationDao.updateLastMessage(conversation.id, preview, now)
                    Result.success(DispatchOutcome(statusMsg, pendingMsg))
                } else {
                    val reason = mmsRes.exceptionOrNull()?.message ?: "MMS dispatch failed"
                    messageDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, reason)
                    Result.failure(mmsRes.exceptionOrNull() ?: IllegalStateException(reason))
                }
            }

            ChannelType.RCS -> {
                val routeViaGoogle = preferences.routeRcsViaGoogleMessages.first()
                if (routeViaGoogle) {
                    SystemDispatchHelper.dispatchSystemMessaging(
                        context = appContext,
                        channelType = ChannelType.RCS,
                        recipients = carrierRecipients,
                        body = trimmedBody,
                        attachments = attachments,
                        preferGoogleMessages = true
                    ).map { statusMsg ->
                        val msg = MessageEntity(
                            id = messageId,
                            conversationId = conversation.id,
                            senderName = "You",
                            isFromMe = true,
                            body = trimmedBody,
                            channelType = ChannelType.RCS,
                            attachmentsJson = BeamJson.encodeAttachments(attachments),
                            timestamp = now,
                            status = MessageDeliveryStatus.HANDED_TO_SYSTEM
                        )
                        messageDao.insertMessage(msg)
                        conversationDao.updateLastMessage(conversation.id, preview, now)
                        DispatchOutcome(statusMsg, msg)
                    }
                } else {
                    val pendingMsg = MessageEntity(
                        id = messageId,
                        conversationId = conversation.id,
                        senderName = "You",
                        isFromMe = true,
                        body = trimmedBody,
                        channelType = ChannelType.RCS,
                        attachmentsJson = BeamJson.encodeAttachments(attachments),
                        timestamp = now,
                        status = MessageDeliveryStatus.SENDING
                    )
                    messageDao.insertMessage(pendingMsg)

                    val rcsRes = if (attachments.isNotEmpty()) {
                        DirectSmsDispatcher.sendDirectMms(
                            context = appContext,
                            messageId = messageId,
                            recipients = carrierRecipients,
                            body = trimmedBody,
                            attachments = attachments
                        )
                    } else {
                        DirectSmsDispatcher.sendDirectSms(
                            context = appContext,
                            messageId = messageId,
                            recipients = carrierRecipients,
                            body = trimmedBody
                        )
                    }
                    if (rcsRes.isSuccess) {
                        conversationDao.updateLastMessage(conversation.id, preview, now)
                        val banner = if (attachments.isNotEmpty()) {
                            "Transmitted media via carrier MMS inside BEAM"
                        } else {
                            "Transmitted via Carrier SMS inside BEAM"
                        }
                        Result.success(DispatchOutcome(banner, pendingMsg))
                    } else {
                        val reason = rcsRes.exceptionOrNull()?.message ?: "Carrier dispatch failed"
                        messageDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, reason)
                        Result.failure(rcsRes.exceptionOrNull() ?: IllegalStateException(reason))
                    }
                }
            }

            ChannelType.EMAIL -> {
                val cfg = integrationDao.getConfig(ChannelType.EMAIL.name)
                val emailCfg = cfg?.extraConfigJson?.let { BeamJson.decodeEmailConfig(it) }
                val toList = buildList {
                    conversation.recipients.forEach { if (it.address.contains("@")) add(it.address) }
                    if (conversation.externalTargetId.contains("@")) add(conversation.externalTargetId)
                }.distinct()

                if (emailCfg != null && cfg.isEnabled && toList.isNotEmpty()) {
                    emailBridge.sendEmail(
                        context = appContext,
                        config = emailCfg,
                        toAddresses = toList,
                        subject = effectiveSubject,
                        body = trimmedBody,
                        attachments = attachments
                    ).map { remoteMsgId ->
                        val msg = MessageEntity(
                            id = messageId,
                            conversationId = conversation.id,
                            senderName = "You",
                            isFromMe = true,
                            subject = effectiveSubject,
                            body = trimmedBody,
                            channelType = ChannelType.EMAIL,
                            attachmentsJson = BeamJson.encodeAttachments(attachments),
                            timestamp = now,
                            status = MessageDeliveryStatus.DELIVERED,
                            externalMessageId = remoteMsgId
                        )
                        messageDao.insertMessage(msg)
                        conversationDao.updateLastMessage(conversation.id, preview, now)
                        DispatchOutcome("Email transmitted via SMTP (${emailCfg.smtpHost})", msg)
                    }
                } else {
                    SystemDispatchHelper.dispatchEmailIntentFallback(
                        context = appContext,
                        recipients = conversation.recipients,
                        subject = effectiveSubject,
                        body = trimmedBody,
                        attachments = attachments
                    ).map { statusMsg ->
                        val msg = MessageEntity(
                            id = messageId,
                            conversationId = conversation.id,
                            senderName = "You",
                            isFromMe = true,
                            subject = effectiveSubject,
                            body = trimmedBody,
                            channelType = ChannelType.EMAIL,
                            attachmentsJson = BeamJson.encodeAttachments(attachments),
                            timestamp = now,
                            status = MessageDeliveryStatus.HANDED_TO_SYSTEM
                        )
                        messageDao.insertMessage(msg)
                        conversationDao.updateLastMessage(conversation.id, preview, now)
                        DispatchOutcome(statusMsg, msg)
                    }
                }
            }

            ChannelType.DISCORD -> {
                val cfg = integrationDao.getConfig(ChannelType.DISCORD.name)
                val targetChannel = conversation.externalTargetId.ifBlank { cfg?.targetChannelId.orEmpty() }
                val webhookUrl = cfg?.primarySecretOrUrl.orEmpty()
                val botToken = cfg?.secondarySecret.orEmpty()

                val remoteResult = when {
                    webhookUrl.startsWith("https://discord") -> {
                        discordBridge.sendWebhookMessage(appContext, webhookUrl, trimmedBody, attachments)
                    }
                    botToken.isNotBlank() && targetChannel.isNotBlank() -> {
                        discordBridge.sendBotMessage(appContext, botToken, targetChannel, trimmedBody, attachments)
                    }
                    else -> Result.failure(
                        IllegalStateException("Configure a Discord Webhook URL or Bot Token in Nexus first.")
                    )
                }

                remoteResult.map { externalId ->
                    val msg = MessageEntity(
                        id = messageId,
                        conversationId = conversation.id,
                        senderName = "You",
                        isFromMe = true,
                        body = trimmedBody,
                        channelType = ChannelType.DISCORD,
                        attachmentsJson = BeamJson.encodeAttachments(attachments),
                        timestamp = now,
                        status = MessageDeliveryStatus.DELIVERED,
                        externalMessageId = externalId
                    )
                    messageDao.insertMessage(msg)
                    conversationDao.updateLastMessage(conversation.id, preview, now)
                    DispatchOutcome("Transmitted live to Discord", msg)
                }
            }

            ChannelType.MESSENGER -> {
                val cfg = integrationDao.getConfig(ChannelType.MESSENGER.name)
                val pageToken = cfg?.primarySecretOrUrl.orEmpty()
                val targetPsid = conversation.externalTargetId.ifBlank { cfg?.targetChannelId.orEmpty() }

                if (pageToken.isNotBlank() && targetPsid.isNotBlank() && attachments.isEmpty()) {
                    val apiRes = messengerBridge.sendGraphMessage(pageToken, targetPsid, trimmedBody)
                    if (apiRes.isSuccess) {
                        val externalId = apiRes.getOrNull()
                        val msg = MessageEntity(
                            id = messageId,
                            conversationId = conversation.id,
                            senderName = "You",
                            isFromMe = true,
                            body = trimmedBody,
                            channelType = ChannelType.MESSENGER,
                            attachmentsJson = "[]",
                            timestamp = now,
                            status = MessageDeliveryStatus.DELIVERED,
                            externalMessageId = externalId
                        )
                        messageDao.insertMessage(msg)
                        conversationDao.updateLastMessage(conversation.id, preview, now)
                        soundPlayer.playSendSound()
                        return Result.success(DispatchOutcome("Transmitted via Meta Graph API", msg))
                    }
                }

                val handle = conversation.externalTargetId.ifBlank {
                    conversation.recipients.firstOrNull()?.address.orEmpty()
                }
                SystemDispatchHelper.dispatchMessengerShareOrDeepLink(
                    context = appContext,
                    handleOrTarget = handle,
                    body = trimmedBody,
                    attachments = attachments
                ).map { statusMsg ->
                    val msg = MessageEntity(
                        id = messageId,
                        conversationId = conversation.id,
                        senderName = "You",
                        isFromMe = true,
                        body = trimmedBody,
                        channelType = ChannelType.MESSENGER,
                        attachmentsJson = BeamJson.encodeAttachments(attachments),
                        timestamp = now,
                        status = MessageDeliveryStatus.HANDED_TO_SYSTEM
                    )
                    messageDao.insertMessage(msg)
                    conversationDao.updateLastMessage(conversation.id, preview, now)
                    DispatchOutcome(statusMsg, msg)
                }
            }
        }

        if (result.isSuccess) {
            soundPlayer.playSendSound()
        } else {
            soundPlayer.playErrorSound()
        }
        return result
    }

    suspend fun retryFailedMessage(
        conversation: ConversationEntity,
        failedMessage: MessageEntity
    ): Result<DispatchOutcome> {
        // Incoming MMS download retry
        if (!failedMessage.isFromMe) {
            val extId = failedMessage.externalMessageId.orEmpty()
            if (extId.startsWith("mms-loc:")) {
                val locationUrl = extId.removePrefix("mms-loc:").trim()
                messageDao.updateMessageContentAndAttachments(
                    messageId = failedMessage.id,
                    body = failedMessage.subject.ifBlank { "Downloading MMS media..." },
                    attachmentsJson = "[]",
                    status = MessageDeliveryStatus.SENDING,
                    statusDetail = "Retrying carrier MMS download"
                )
                val senderAddr = conversation.recipients.firstOrNull()?.address ?: failedMessage.senderName
                val dlRes = DirectSmsDispatcher.downloadIncomingMms(
                    context = appContext,
                    messageId = failedMessage.id,
                    conversationId = conversation.id,
                    senderAddress = senderAddr,
                    senderName = failedMessage.senderName,
                    contentLocation = locationUrl
                )
                return if (dlRes.isSuccess) {
                    Result.success(
                        DispatchOutcome(
                            "Re-requesting MMS photo/video from carrier...",
                            failedMessage.copy(status = MessageDeliveryStatus.SENDING)
                        )
                    )
                } else {
                    val reason = dlRes.exceptionOrNull()?.message ?: "MMS download retry failed"
                    messageDao.updateMessageStatus(failedMessage.id, MessageDeliveryStatus.FAILED, reason)
                    soundPlayer.playErrorSound()
                    Result.failure(dlRes.exceptionOrNull() ?: IllegalStateException(reason))
                }
            } else {
                // Fallback: sync device MMS store in case carrier stored it in Telephony.Mms
                val synced = syncDeviceSmsInbox()
                return synced.map { count ->
                    DispatchOutcome(
                        if (count > 0) "Synced $count MMS/SMS message(s)" else "Checked device MMS store",
                        failedMessage
                    )
                }
            }
        }

        val result = sendMessage(
            conversation = conversation,
            body = failedMessage.body,
            attachments = failedMessage.attachments,
            subjectOverride = failedMessage.subject.ifBlank { null },
            overrideChannel = failedMessage.channelType
        )
        if (result.isSuccess) {
            messageDao.deleteMessage(failedMessage.id)
        }
        return result
    }

    suspend fun scheduleMessage(
        conversation: ConversationEntity,
        body: String,
        attachments: List<AttachmentItem>,
        scheduledAtMillis: Long,
        subject: String = conversation.subject,
        channelType: ChannelType = conversation.channelType
    ): Result<ScheduledMessageEntity> {
        val now = System.currentTimeMillis()
        if (scheduledAtMillis <= now + 5_000L) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalArgumentException("Select a scheduled time at least 10 seconds ahead."))
        }
        if (body.isBlank() && attachments.isEmpty()) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalArgumentException("Enter a message or attach a file to schedule."))
        }

        val effectiveChannel = if (channelType == ChannelType.SMS && attachments.isNotEmpty()) {
            ChannelType.MMS
        } else {
            channelType
        }

        val scheduledId = UUID.randomUUID().toString()
        val delayMillis = (scheduledAtMillis - now).coerceAtLeast(5_000L)
        val workRequest = OneTimeWorkRequestBuilder<ScheduledBeamWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString(ScheduledBeamWorker.KEY_SCHEDULED_ID, scheduledId).build())
            .build()

        val entity = ScheduledMessageEntity(
            id = scheduledId,
            conversationId = conversation.id,
            conversationTitle = conversation.title,
            channelType = effectiveChannel,
            recipientsJson = conversation.recipientsJson,
            externalTargetId = conversation.externalTargetId,
            subject = subject.trim(),
            body = body.trim(),
            attachmentsJson = BeamJson.encodeAttachments(attachments),
            scheduledAtMillis = scheduledAtMillis,
            createdAtMillis = now,
            status = ScheduledBeamStatus.PENDING,
            workRequestId = workRequest.id.toString()
        )
        scheduledDao.upsertScheduled(entity)
        workManager.enqueue(workRequest)
        soundPlayer.playSendSound()
        return Result.success(entity)
    }

    suspend fun dispatchScheduledNow(scheduled: ScheduledMessageEntity): Result<String> {
        val conv = conversationDao.getConversationById(scheduled.conversationId)
            ?: ConversationEntity(
                id = scheduled.conversationId,
                title = scheduled.conversationTitle,
                isGroup = scheduled.recipients.size > 1,
                channelType = scheduled.channelType,
                recipientsJson = scheduled.recipientsJson,
                externalTargetId = scheduled.externalTargetId,
                subject = scheduled.subject
            ).also { conversationDao.upsertConversation(it) }

        val res = sendMessage(
            conversation = conv,
            body = scheduled.body,
            attachments = scheduled.attachments,
            subjectOverride = scheduled.subject,
            overrideChannel = scheduled.channelType
        )
        return res.map { outcome ->
            scheduled.workRequestId?.let { runCatching { workManager.cancelWorkById(UUID.fromString(it)) } }
            scheduledDao.updateStatus(scheduled.id, ScheduledBeamStatus.SENT, null)
            outcome.statusText
        }
    }

    suspend fun cancelScheduledBeam(scheduled: ScheduledMessageEntity) {
        scheduled.workRequestId?.let { id ->
            runCatching { workManager.cancelWorkById(UUID.fromString(id)) }
        }
        scheduledDao.updateStatus(scheduled.id, ScheduledBeamStatus.CANCELLED, null)
    }

    suspend fun deleteScheduledBeam(id: String) {
        scheduledDao.getScheduledById(id)?.workRequestId?.let { workId ->
            runCatching { workManager.cancelWorkById(UUID.fromString(workId)) }
        }
        scheduledDao.deleteScheduled(id)
    }

    suspend fun syncDeviceSmsInbox(): Result<Int> {
        val smsRecords = DirectSmsDispatcher.readRecentDeviceSms(appContext, limit = 80).getOrElse {
            soundPlayer.playErrorSound()
            return Result.failure(it)
        }
        val mmsRecords = DirectSmsDispatcher.readRecentDeviceMms(
            context = appContext,
            limit = 25,
            isAlreadyImported = { sysId -> messageDao.existsByExternalId(sysId) }
        ).getOrDefault(emptyList())

        var imported = 0
        val existingConversations = conversationDao.getAllConversationsOnce().toMutableList()

        suspend fun resolveOrCreateCarrierConv(
            address: String,
            defaultChannel: ChannelType,
            previewText: String,
            timestamp: Long,
            isFromMe: Boolean
        ): Pair<ConversationEntity, String> {
            val normKey = ContactDirectoryHelper.normalizePhoneKey(address)
            var conv = existingConversations.firstOrNull { c ->
                !c.isGroup &&
                    (c.channelType == ChannelType.SMS ||
                        c.channelType == ChannelType.MMS ||
                        c.channelType == ChannelType.RCS) &&
                    c.recipients.any { ContactDirectoryHelper.normalizePhoneKey(it.address) == normKey }
            }
            val existingCandidate = conv?.recipients
                ?.firstOrNull { ContactDirectoryHelper.normalizePhoneKey(it.address) == normKey }
                ?.name
                ?.takeIf { ContactDirectoryHelper.isMeaningfulContactName(it, address) }
                ?: conv?.title?.takeIf {
                    !conv.isGroup && ContactDirectoryHelper.isMeaningfulContactName(it, address)
                }
            val resolvedName = ContactDirectoryHelper.resolveAndCacheContactName(
                context = appContext,
                contactLinkDao = contactLinkDao,
                address = address,
                preferredName = existingCandidate
            )

            if (conv == null) {
                conv = ConversationEntity(
                    id = UUID.randomUUID().toString(),
                    title = resolvedName,
                    isGroup = false,
                    channelType = defaultChannel,
                    recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo(resolvedName, address))),
                    lastMessagePreview = previewText,
                    lastMessageTimestamp = timestamp,
                    unreadCount = if (isFromMe) 0 else 1
                )
                conversationDao.upsertConversation(conv)
                existingConversations.add(conv)
            } else {
                if (ContactDirectoryHelper.isMeaningfulContactName(resolvedName, address) &&
                    !ContactDirectoryHelper.isMeaningfulContactName(conv.title, address)
                ) {
                    val upgraded = conv.copy(
                        title = resolvedName,
                        recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo(resolvedName, address)))
                    )
                    conversationDao.updateTitleAndRecipients(
                        conversationId = conv.id,
                        title = resolvedName,
                        recipientsJson = upgraded.recipientsJson,
                        isGroup = false
                    )
                    val idx = existingConversations.indexOfFirst { it.id == conv.id }
                    if (idx >= 0) existingConversations[idx] = upgraded
                    conv = upgraded
                }
                if (timestamp >= conv.lastMessageTimestamp) {
                    conversationDao.updateLastMessage(conv.id, previewText, timestamp)
                }
            }
            return conv to resolvedName
        }

        smsRecords.forEach { rec ->
            if (!messageDao.existsByExternalId(rec.systemId)) {
                val (conv, resolvedName) = resolveOrCreateCarrierConv(
                    address = rec.address,
                    defaultChannel = ChannelType.SMS,
                    previewText = rec.body,
                    timestamp = rec.timestamp,
                    isFromMe = rec.isFromMe
                )
                messageDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conv.id,
                        senderName = if (rec.isFromMe) "You" else resolvedName,
                        isFromMe = rec.isFromMe,
                        body = rec.body,
                        channelType = ChannelType.SMS,
                        timestamp = rec.timestamp,
                        status = MessageDeliveryStatus.DELIVERED,
                        externalMessageId = rec.systemId
                    )
                )
                imported++
            }
        }

        mmsRecords.forEach { mms ->
            if (!messageDao.existsByExternalId(mms.systemId)) {
                val preview = mms.body.ifBlank {
                    "${mms.attachments.size} attachment${if (mms.attachments.size > 1) "s" else ""}"
                }
                val (conv, resolvedName) = resolveOrCreateCarrierConv(
                    address = mms.address,
                    defaultChannel = ChannelType.MMS,
                    previewText = preview,
                    timestamp = mms.timestamp,
                    isFromMe = mms.isFromMe
                )
                messageDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conv.id,
                        senderName = if (mms.isFromMe) "You" else resolvedName,
                        isFromMe = mms.isFromMe,
                        body = mms.body,
                        channelType = ChannelType.MMS,
                        attachmentsJson = BeamJson.encodeAttachments(mms.attachments),
                        timestamp = mms.timestamp,
                        status = MessageDeliveryStatus.DELIVERED,
                        externalMessageId = mms.systemId
                    )
                )
                imported++
            }
        }

        relinkAllContactNames()
        if (imported > 0) soundPlayer.playReceiveSound()
        return Result.success(imported)
    }

    suspend fun saveAndVerifyEmailConfig(config: EmailBridgeConfig): Result<String> {
        val verified = emailBridge.verifyCredentials(config).getOrElse {
            soundPlayer.playErrorSound()
            return Result.failure(it)
        }
        integrationDao.upsertConfig(
            IntegrationConfigEntity(
                channelKey = ChannelType.EMAIL.name,
                isEnabled = true,
                primarySecretOrUrl = config.emailAddress,
                secondarySecret = config.password,
                targetChannelId = config.smtpHost,
                displayName = config.emailAddress,
                extraConfigJson = BeamJson.encodeEmailConfig(config),
                lastStatusText = verified,
                lastVerifiedAt = System.currentTimeMillis()
            )
        )
        soundPlayer.playReceiveSound()
        return Result.success(verified)
    }

    suspend fun syncEmailInbox(): Result<Int> {
        val cfg = integrationDao.getConfig(ChannelType.EMAIL.name)
        val emailCfg = cfg?.extraConfigJson?.let { BeamJson.decodeEmailConfig(it) }
        if (emailCfg == null || !cfg.isEnabled) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalStateException("Configure your Email account in Nexus first."))
        }
        val remoteEmails = emailBridge.fetchInboxEmails(emailCfg, limit = 15).getOrElse {
            soundPlayer.playErrorSound()
            return Result.failure(it)
        }
        var imported = 0
        val existingConvs = conversationDao.getAllConversationsOnce().toMutableList()
        remoteEmails.forEach { email ->
            val extId = "email-${email.messageId}-${email.uid}"
            if (!messageDao.existsByExternalId(extId)) {
                var conv = existingConvs.firstOrNull { c ->
                    c.channelType == ChannelType.EMAIL &&
                        c.recipients.any { it.address.equals(email.fromAddress, ignoreCase = true) }
                }
                val preview = "[${email.subject}] ${email.body}"
                if (conv == null) {
                    conv = ConversationEntity(
                        id = UUID.randomUUID().toString(),
                        title = email.fromName,
                        isGroup = false,
                        channelType = ChannelType.EMAIL,
                        recipientsJson = BeamJson.encodeRecipients(
                            listOf(RecipientInfo(email.fromName, email.fromAddress))
                        ),
                        subject = email.subject,
                        lastMessagePreview = preview,
                        lastMessageTimestamp = email.timestamp,
                        unreadCount = 1
                    )
                    conversationDao.upsertConversation(conv)
                    existingConvs.add(conv)
                } else {
                    conversationDao.updateIncomingLastMessage(conv.id, preview, email.timestamp)
                }

                messageDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conv.id,
                        senderName = email.fromName,
                        isFromMe = false,
                        subject = email.subject,
                        body = email.body,
                        channelType = ChannelType.EMAIL,
                        timestamp = email.timestamp,
                        status = MessageDeliveryStatus.DELIVERED,
                        externalMessageId = extId
                    )
                )
                imported++
            }
        }
        if (imported > 0) soundPlayer.playReceiveSound()
        return Result.success(imported)
    }

    suspend fun saveAndVerifyDiscordConfig(
        webhookUrl: String,
        botToken: String,
        channelId: String
    ): Result<String> {
        val cleanWebhook = webhookUrl.trim()
        val cleanToken = botToken.trim()
        val cleanChannel = channelId.trim()

        if (cleanWebhook.isBlank() && (cleanToken.isBlank() || cleanChannel.isBlank())) {
            soundPlayer.playErrorSound()
            return Result.failure(
                IllegalArgumentException("Provide a Discord Webhook URL or a Bot Token + Channel ID.")
            )
        }

        val statusSummary = if (cleanWebhook.isNotBlank()) {
            val info = discordBridge.verifyWebhook(cleanWebhook).getOrElse {
                soundPlayer.playErrorSound()
                return Result.failure(it)
            }
            val resolvedChannel = cleanChannel.ifBlank { info.channelId }
            integrationDao.upsertConfig(
                IntegrationConfigEntity(
                    channelKey = ChannelType.DISCORD.name,
                    isEnabled = true,
                    primarySecretOrUrl = cleanWebhook,
                    secondarySecret = cleanToken,
                    targetChannelId = resolvedChannel,
                    displayName = info.name,
                    lastStatusText = "Verified webhook: ${info.name}",
                    lastVerifiedAt = System.currentTimeMillis()
                )
            )
            "Verified Discord webhook: ${info.name}"
        } else {
            val synced = discordBridge.fetchChannelMessages(cleanToken, cleanChannel, 5).getOrElse {
                soundPlayer.playErrorSound()
                return Result.failure(it)
            }
            integrationDao.upsertConfig(
                IntegrationConfigEntity(
                    channelKey = ChannelType.DISCORD.name,
                    isEnabled = true,
                    primarySecretOrUrl = "",
                    secondarySecret = cleanToken,
                    targetChannelId = cleanChannel,
                    displayName = "Discord #$cleanChannel",
                    lastStatusText = "Bot connected (${synced.size} recent messages)",
                    lastVerifiedAt = System.currentTimeMillis()
                )
            )
            "Connected Discord Bot to channel $cleanChannel"
        }
        soundPlayer.playReceiveSound()
        return Result.success(statusSummary)
    }

    suspend fun syncDiscordChannelIntoConversation(conversationId: String): Result<Int> {
        val cfg = integrationDao.getConfig(ChannelType.DISCORD.name)
        if (cfg == null) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalStateException("Configure Discord in Nexus first."))
        }
        val conv = conversationDao.getConversationById(conversationId)
        if (conv == null) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalStateException("Conversation not found."))
        }

        val channelId = conv.externalTargetId.ifBlank { cfg.targetChannelId }
        if (cfg.secondarySecret.isBlank() || channelId.isBlank()) {
            soundPlayer.playErrorSound()
            return Result.failure(
                IllegalStateException("Syncing history requires a Discord Bot Token and Channel ID in Nexus.")
            )
        }

        val remoteMessages = discordBridge.fetchChannelMessages(cfg.secondarySecret, channelId, 25)
            .getOrElse {
                soundPlayer.playErrorSound()
                return Result.failure(it)
            }

        var insertedCount = 0
        var latestText = conv.lastMessagePreview
        var latestTs = conv.lastMessageTimestamp

        remoteMessages.forEach { remote ->
            if (!messageDao.existsByExternalId(remote.id)) {
                val parsedTs = parseIsoTimestamp(remote.timestamp)
                val mappedAttachments = remote.attachments.map { att ->
                    val ext = att.filename.substringAfterLast('.', "").lowercase()
                    val ct = att.contentType.orEmpty()
                    val inferredMime = when {
                        ct.isNotBlank() -> ct
                        ext == "png" -> "image/png"
                        ext == "jpg" || ext == "jpeg" -> "image/jpeg"
                        ext == "webp" -> "image/webp"
                        ext == "gif" -> "image/gif"
                        ext == "mp4" -> "video/mp4"
                        else -> "application/octet-stream"
                    }
                    AttachmentItem(
                        uriString = att.url,
                        displayName = att.filename,
                        mimeType = inferredMime,
                        sizeBytes = att.size
                    )
                }
                val textBody = remote.content.trim().ifBlank {
                    if (mappedAttachments.isNotEmpty()) "" else "[Attachment]"
                }
                val previewLabel = textBody.ifBlank {
                    "[${mappedAttachments.joinToString { it.displayName }}]"
                }
                messageDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conversationId,
                        senderName = remote.author.globalName ?: remote.author.username,
                        isFromMe = false,
                        body = textBody,
                        channelType = ChannelType.DISCORD,
                        attachmentsJson = BeamJson.encodeAttachments(mappedAttachments),
                        timestamp = parsedTs,
                        status = MessageDeliveryStatus.DELIVERED,
                        externalMessageId = remote.id
                    )
                )
                insertedCount++
                if (parsedTs >= latestTs) {
                    latestTs = parsedTs
                    latestText = previewLabel
                }
            }
        }
        if (insertedCount > 0) {
            conversationDao.updateLastMessage(conversationId, latestText, latestTs)
            soundPlayer.playReceiveSound()
        }
        return Result.success(insertedCount)
    }

    suspend fun saveAndVerifyMessengerConfig(
        pageAccessToken: String,
        defaultRecipientPsid: String,
        defaultMeHandle: String
    ): Result<String> {
        val token = pageAccessToken.trim()
        val psid = defaultRecipientPsid.trim()
        val handle = defaultMeHandle.trim()

        if (token.isNotBlank()) {
            val page = messengerBridge.verifyPageToken(token).getOrElse {
                soundPlayer.playErrorSound()
                return Result.failure(it)
            }
            integrationDao.upsertConfig(
                IntegrationConfigEntity(
                    channelKey = ChannelType.MESSENGER.name,
                    isEnabled = true,
                    primarySecretOrUrl = token,
                    secondarySecret = handle,
                    targetChannelId = psid,
                    displayName = page.name,
                    lastStatusText = "Graph API verified: ${page.name}",
                    lastVerifiedAt = System.currentTimeMillis()
                )
            )
            soundPlayer.playReceiveSound()
            return Result.success("Connected Meta Page: ${page.name}")
        }

        if (handle.isNotBlank()) {
            integrationDao.upsertConfig(
                IntegrationConfigEntity(
                    channelKey = ChannelType.MESSENGER.name,
                    isEnabled = true,
                    primarySecretOrUrl = "",
                    secondarySecret = handle,
                    targetChannelId = psid,
                    displayName = "m.me/$handle",
                    lastStatusText = "Deep-link bridge active (m.me/$handle)",
                    lastVerifiedAt = System.currentTimeMillis()
                )
            )
            soundPlayer.playReceiveSound()
            return Result.success("Saved Messenger handle m.me/$handle")
        }

        soundPlayer.playErrorSound()
        return Result.failure(
            IllegalArgumentException("Enter a Meta Page Access Token or an m.me username handle.")
        )
    }

    suspend fun syncMessengerInbox(): Result<Int> {
        val cfg = integrationDao.getConfig(ChannelType.MESSENGER.name)
        val token = cfg?.primarySecretOrUrl.orEmpty()
        if (token.isBlank()) {
            soundPlayer.playErrorSound()
            return Result.failure(IllegalStateException("Messenger sync requires a Meta Page Access Token in Nexus."))
        }
        val threads = messengerBridge.fetchPageConversations(token).getOrElse {
            soundPlayer.playErrorSound()
            return Result.failure(it)
        }
        var imported = 0
        val existingConvs = conversationDao.getAllConversationsOnce().toMutableList()
        threads.forEach { thread ->
            val otherParticipant = thread.participants.data.firstOrNull()
            val psid = otherParticipant?.id.orEmpty().ifBlank { thread.id }
            val title = otherParticipant?.name?.ifBlank { "Messenger User" } ?: "Messenger Thread"

            var conv = existingConvs.firstOrNull {
                it.channelType == ChannelType.MESSENGER && it.externalTargetId == psid
            }
            if (conv == null) {
                conv = ConversationEntity(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    isGroup = thread.participants.data.size > 2,
                    channelType = ChannelType.MESSENGER,
                    recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo(title, psid))),
                    externalTargetId = psid
                )
                conversationDao.upsertConversation(conv)
                existingConvs.add(conv)
            }
            thread.messages.data.reversed().forEach { remote ->
                if (!messageDao.existsByExternalId(remote.id) && remote.message.isNotBlank()) {
                    val ts = parseIsoTimestamp(remote.createdTime)
                    messageDao.insertMessage(
                        MessageEntity(
                            id = UUID.randomUUID().toString(),
                            conversationId = conv.id,
                            senderName = remote.from?.name?.ifBlank { title } ?: title,
                            isFromMe = false,
                            body = remote.message,
                            channelType = ChannelType.MESSENGER,
                            timestamp = ts,
                            status = MessageDeliveryStatus.DELIVERED,
                            externalMessageId = remote.id
                        )
                    )
                    conversationDao.updateIncomingLastMessage(conv.id, remote.message, ts)
                    imported++
                }
            }
        }
        if (imported > 0) soundPlayer.playReceiveSound()
        return Result.success(imported)
    }

    suspend fun disconnectIntegration(channelType: ChannelType) {
        integrationDao.upsertConfig(
            IntegrationConfigEntity(
                channelKey = channelType.name,
                isEnabled = false,
                lastStatusText = "Disconnected"
            )
        )
    }

    private fun parseIsoTimestamp(iso: String): Long {
        if (iso.isBlank()) return System.currentTimeMillis()
        val cleaned = iso.substringBefore(".").substringBefore("+") + "Z"
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(cleaned)?.time
        }.getOrNull() ?: System.currentTimeMillis()
    }
}
