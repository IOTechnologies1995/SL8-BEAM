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
import com.example.data.local.ConversationEntity
import com.example.data.local.IntegrationConfigEntity
import com.example.data.local.MessageEntity
import com.example.data.local.ScheduledMessageEntity
import com.example.data.remote.DiscordBridgeService
import com.example.data.remote.EmailBridgeService
import com.example.data.remote.MessengerBridgeService
import com.example.model.AttachmentItem
import com.example.model.BeamAccentPreset
import com.example.model.BeamCustomizationConfig
import com.example.model.BeamNotificationStyle
import com.example.model.BeamShapeStyle
import com.example.model.BeamToneStyle
import com.example.model.BeamUiDensity
import com.example.model.CarrierRcsDiagnostics
import com.example.model.ChannelType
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

    suspend fun setAccentPreset(preset: BeamAccentPreset) {
        BeamNotificationHelper.accentArgb = preset.primaryHex.toInt()
        preferences.setAccentPreset(preset)
    }

    suspend fun setShapeStyle(style: BeamShapeStyle) = preferences.setShapeStyle(style)

    suspend fun setUiDensity(density: BeamUiDensity) = preferences.setUiDensity(density)

    suspend fun setShowHudGrid(show: Boolean) = preferences.setShowHudGrid(show)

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

    suspend fun createOrFindExternalConversation(
        channelType: ChannelType,
        recipientAddress: String
    ): String {
        val clean = recipientAddress.trim()
        val existing = conversationDao.getAllConversationsOnce().firstOrNull { conv ->
            conv.channelType == channelType &&
                conv.recipients.any { it.address.equals(clean, ignoreCase = true) }
        }
        if (existing != null) return existing.id
        val created = createConversation(
            title = clean,
            channelType = channelType,
            recipients = listOf(RecipientInfo(name = clean, address = clean))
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
        val cleanTitle = title.trim().ifBlank {
            when {
                recipients.size > 1 -> recipients.joinToString(", ") { it.name.ifBlank { it.address } }
                recipients.size == 1 -> recipients.first().let { it.name.ifBlank { it.address } }
                externalTargetId.isNotBlank() -> externalTargetId
                else -> "${channelType.displayName} Channel"
            }
        }
        val entity = ConversationEntity(
            id = UUID.randomUUID().toString(),
            title = cleanTitle,
            isGroup = recipients.size > 1,
            channelType = channelType,
            recipientsJson = BeamJson.encodeRecipients(recipients),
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
        conversationDao.updateRecipients(
            conversationId = conversationId,
            recipientsJson = BeamJson.encodeRecipients(recipients),
            isGroup = recipients.size > 1
        )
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
                    val isDirectSms = statusMsg.startsWith("Transmitted", ignoreCase = true)
                    val finalStatus = if (isDirectSms) {
                        MessageDeliveryStatus.SENDING
                    } else {
                        messageDao.updateMessageStatus(messageId, MessageDeliveryStatus.HANDED_TO_SYSTEM, "")
                        MessageDeliveryStatus.HANDED_TO_SYSTEM
                    }
                    conversationDao.updateLastMessage(conversation.id, preview, now)
                    Result.success(DispatchOutcome(statusMsg, pendingMsg.copy(status = finalStatus)))
                } else {
                    val reason = mmsRes.exceptionOrNull()?.message ?: "MMS dispatch failed"
                    messageDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, reason)
                    Result.failure(mmsRes.exceptionOrNull() ?: IllegalStateException(reason))
                }
            }

            ChannelType.RCS -> {
                val routeViaGoogle = preferences.routeRcsViaGoogleMessages.first()
                if (routeViaGoogle || attachments.isNotEmpty()) {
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
                        attachmentsJson = "[]",
                        timestamp = now,
                        status = MessageDeliveryStatus.SENDING
                    )
                    messageDao.insertMessage(pendingMsg)

                    val rcsRes = DirectSmsDispatcher.sendDirectSms(
                        context = appContext,
                        messageId = messageId,
                        recipients = carrierRecipients,
                        body = trimmedBody
                    )
                    if (rcsRes.isSuccess) {
                        conversationDao.updateLastMessage(conversation.id, preview, now)
                        Result.success(
                            DispatchOutcome(
                                "Transmitted via Carrier SMS (RCS fallback)",
                                pendingMsg
                            )
                        )
                    } else {
                        val reason = rcsRes.exceptionOrNull()?.message ?: "RCS carrier dispatch failed"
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
        val records = DirectSmsDispatcher.readRecentDeviceSms(appContext, limit = 80).getOrElse {
            soundPlayer.playErrorSound()
            return Result.failure(it)
        }
        var imported = 0
        val existingConversations = conversationDao.getAllConversationsOnce().toMutableList()

        records.forEach { rec ->
            if (!messageDao.existsByExternalId(rec.systemId)) {
                val normAddr = rec.address.filter(Char::isDigit).takeLast(10).ifEmpty { rec.address }
                var conv = existingConversations.firstOrNull { c ->
                    (c.channelType == ChannelType.SMS || c.channelType == ChannelType.MMS) &&
                        c.recipients.any {
                            it.address.filter(Char::isDigit).takeLast(10).ifEmpty { it.address } == normAddr
                        }
                }
                if (conv == null) {
                    conv = ConversationEntity(
                        id = UUID.randomUUID().toString(),
                        title = rec.address,
                        isGroup = false,
                        channelType = ChannelType.SMS,
                        recipientsJson = BeamJson.encodeRecipients(listOf(RecipientInfo(rec.address, rec.address))),
                        lastMessagePreview = rec.body,
                        lastMessageTimestamp = rec.timestamp,
                        unreadCount = if (rec.isFromMe) 0 else 1
                    )
                    conversationDao.upsertConversation(conv)
                    existingConversations.add(conv)
                } else if (rec.timestamp >= conv.lastMessageTimestamp) {
                    conversationDao.updateLastMessage(conv.id, rec.body, rec.timestamp)
                }

                messageDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conv.id,
                        senderName = if (rec.isFromMe) "You" else rec.address,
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
                val attachmentDesc = if (remote.attachments.isNotEmpty()) {
                    "\n[${remote.attachments.joinToString { it.filename }}]"
                } else ""
                val textBody = (remote.content + attachmentDesc).trim().ifBlank { "[Attachment]" }
                messageDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = conversationId,
                        senderName = remote.author.globalName ?: remote.author.username,
                        isFromMe = false,
                        body = textBody,
                        channelType = ChannelType.DISCORD,
                        timestamp = parsedTs,
                        status = MessageDeliveryStatus.DELIVERED,
                        externalMessageId = remote.id
                    )
                )
                insertedCount++
                if (parsedTs >= latestTs) {
                    latestTs = parsedTs
                    latestText = textBody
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
