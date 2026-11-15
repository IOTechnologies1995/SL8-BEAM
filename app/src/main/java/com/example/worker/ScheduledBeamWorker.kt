package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.BeamApplication
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.local.BeamJson
import com.example.data.local.MessageEntity
import com.example.model.ChannelType
import com.example.model.MessageDeliveryStatus
import com.example.model.ScheduledBeamStatus
import java.util.UUID

class ScheduledBeamWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val scheduledId = inputData.getString(KEY_SCHEDULED_ID) ?: return Result.failure()
        val app = applicationContext as? BeamApplication ?: return Result.failure()
        val container = app.container
        val scheduledDao = container.database.scheduledMessageDao()
        val messageDao = container.database.messageDao()
        val conversationDao = container.database.conversationDao()
        val integrationDao = container.database.integrationConfigDao()
        val soundPlayer = container.soundPlayer

        val scheduled = scheduledDao.getScheduledById(scheduledId) ?: return Result.success()
        if (scheduled.status != ScheduledBeamStatus.PENDING) {
            return Result.success()
        }

        return when (scheduled.channelType) {
            ChannelType.SMS -> {
                val msgId = UUID.randomUUID().toString()
                val res = DirectSmsDispatcher.sendDirectSms(
                    context = applicationContext,
                    messageId = msgId,
                    recipients = scheduled.recipients,
                    body = scheduled.body
                )
                res.fold(
                    onSuccess = {
                        val now = System.currentTimeMillis()
                        messageDao.insertMessage(
                            MessageEntity(
                                id = msgId,
                                conversationId = scheduled.conversationId,
                                senderName = "You",
                                isFromMe = true,
                                body = scheduled.body,
                                channelType = ChannelType.SMS,
                                timestamp = now,
                                status = MessageDeliveryStatus.SENT
                            )
                        )
                        conversationDao.updateLastMessage(scheduled.conversationId, scheduled.body, now)
                        scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.SENT, null)
                        soundPlayer.playSendSound()
                        BeamNotificationHelper.showScheduledNotification(
                            context = applicationContext,
                            notificationId = scheduledId.hashCode(),
                            title = "SMS Beam Sent • ${scheduled.conversationTitle}",
                            body = scheduled.body,
                            conversationId = scheduled.conversationId,
                            scheduledId = scheduledId
                        )
                        Result.success()
                    },
                    onFailure = { err ->
                        soundPlayer.playErrorSound()
                        scheduledDao.updateStatus(
                            scheduledId,
                            ScheduledBeamStatus.AWAITING_HANDOFF,
                            err.message
                        )
                        BeamNotificationHelper.showScheduledNotification(
                            context = applicationContext,
                            notificationId = scheduledId.hashCode(),
                            title = "SMS Beam Ready • ${scheduled.conversationTitle}",
                            body = "Tap to dispatch: ${scheduled.body}",
                            conversationId = scheduled.conversationId,
                            scheduledId = scheduledId
                        )
                        Result.success()
                    }
                )
            }

            ChannelType.MMS, ChannelType.RCS -> {
                scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.AWAITING_HANDOFF, null)
                BeamNotificationHelper.showScheduledNotification(
                    context = applicationContext,
                    notificationId = scheduledId.hashCode(),
                    title = "${scheduled.channelType.protocolTag} Beam Ready • ${scheduled.conversationTitle}",
                    body = "Tap to transmit: ${scheduled.body.ifBlank { "${scheduled.attachments.size} attachment(s)" }}",
                    conversationId = scheduled.conversationId,
                    scheduledId = scheduledId
                )
                Result.success()
            }

            ChannelType.EMAIL -> {
                val cfg = integrationDao.getConfig(ChannelType.EMAIL.name)
                val emailCfg = cfg?.extraConfigJson?.let { BeamJson.decodeEmailConfig(it) }
                val toList = buildList {
                    scheduled.recipients.forEach { if (it.address.contains("@")) add(it.address) }
                    if (scheduled.externalTargetId.contains("@")) add(scheduled.externalTargetId)
                }.distinct()

                if (emailCfg != null && cfg.isEnabled && toList.isNotEmpty()) {
                    val subject = scheduled.subject.ifBlank { "BEAM Scheduled Email" }
                    val res = container.emailBridge.sendEmail(
                        context = applicationContext,
                        config = emailCfg,
                        toAddresses = toList,
                        subject = subject,
                        body = scheduled.body,
                        attachments = scheduled.attachments
                    )
                    res.fold(
                        onSuccess = { remoteId ->
                            val now = System.currentTimeMillis()
                            messageDao.insertMessage(
                                MessageEntity(
                                    id = UUID.randomUUID().toString(),
                                    conversationId = scheduled.conversationId,
                                    senderName = "You",
                                    isFromMe = true,
                                    subject = subject,
                                    body = scheduled.body,
                                    channelType = ChannelType.EMAIL,
                                    attachmentsJson = scheduled.attachmentsJson,
                                    timestamp = now,
                                    status = MessageDeliveryStatus.DELIVERED,
                                    externalMessageId = remoteId
                                )
                            )
                            conversationDao.updateLastMessage(
                                scheduled.conversationId,
                                "[$subject] ${scheduled.body}",
                                now
                            )
                            scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.SENT, null)
                            soundPlayer.playSendSound()
                            BeamNotificationHelper.showScheduledNotification(
                                context = applicationContext,
                                notificationId = scheduledId.hashCode(),
                                title = "Email Sent • $subject",
                                body = scheduled.body,
                                conversationId = scheduled.conversationId,
                                scheduledId = scheduledId
                            )
                            Result.success()
                        },
                        onFailure = { err ->
                            soundPlayer.playErrorSound()
                            scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.FAILED, err.message)
                            BeamNotificationHelper.showScheduledNotification(
                                context = applicationContext,
                                notificationId = scheduledId.hashCode(),
                                title = "Email Beam Fault • ${scheduled.conversationTitle}",
                                body = err.message ?: "SMTP transmission error",
                                conversationId = scheduled.conversationId,
                                scheduledId = scheduledId
                            )
                            Result.failure()
                        }
                    )
                } else {
                    scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.AWAITING_HANDOFF, null)
                    BeamNotificationHelper.showScheduledNotification(
                        context = applicationContext,
                        notificationId = scheduledId.hashCode(),
                        title = "Email Beam Ready • ${scheduled.conversationTitle}",
                        body = "Tap to dispatch via mail client: ${scheduled.body}",
                        conversationId = scheduled.conversationId,
                        scheduledId = scheduledId
                    )
                    Result.success()
                }
            }

            ChannelType.DISCORD -> {
                val cfg = integrationDao.getConfig(ChannelType.DISCORD.name)
                val targetChannel = scheduled.externalTargetId.ifBlank { cfg?.targetChannelId.orEmpty() }
                val primary = cfg?.primarySecretOrUrl.orEmpty()
                val sendResult = when {
                    primary.startsWith("https://discord") -> {
                        container.discordBridge.sendWebhookMessage(
                            context = applicationContext,
                            webhookUrl = primary,
                            content = scheduled.body,
                            attachments = scheduled.attachments
                        )
                    }
                    cfg != null && cfg.secondarySecret.isNotBlank() && targetChannel.isNotBlank() -> {
                        container.discordBridge.sendBotMessage(
                            context = applicationContext,
                            botToken = cfg.secondarySecret,
                            channelId = targetChannel,
                            content = scheduled.body,
                            attachments = scheduled.attachments
                        )
                    }
                    else -> kotlin.Result.failure(
                        IllegalStateException("Discord bridge not configured for background send.")
                    )
                }

                sendResult.fold(
                    onSuccess = { remoteId ->
                        val now = System.currentTimeMillis()
                        messageDao.insertMessage(
                            MessageEntity(
                                id = UUID.randomUUID().toString(),
                                conversationId = scheduled.conversationId,
                                senderName = "You",
                                isFromMe = true,
                                body = scheduled.body,
                                channelType = ChannelType.DISCORD,
                                attachmentsJson = scheduled.attachmentsJson,
                                timestamp = now,
                                status = MessageDeliveryStatus.DELIVERED,
                                externalMessageId = remoteId
                            )
                        )
                        conversationDao.updateLastMessage(
                            conversationId = scheduled.conversationId,
                            preview = scheduled.body.ifBlank { "${scheduled.attachments.size} attachment(s)" },
                            timestamp = now
                        )
                        scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.SENT, null)
                        soundPlayer.playSendSound()
                        BeamNotificationHelper.showScheduledNotification(
                            context = applicationContext,
                            notificationId = scheduledId.hashCode(),
                            title = "Discord Beam Sent • ${scheduled.conversationTitle}",
                            body = scheduled.body.ifBlank { "Scheduled Discord attachment delivered." },
                            conversationId = scheduled.conversationId,
                            scheduledId = scheduledId
                        )
                        Result.success()
                    },
                    onFailure = { err ->
                        soundPlayer.playErrorSound()
                        scheduledDao.updateStatus(
                            scheduledId,
                            ScheduledBeamStatus.FAILED,
                            err.message ?: "Discord dispatch failed"
                        )
                        BeamNotificationHelper.showScheduledNotification(
                            context = applicationContext,
                            notificationId = scheduledId.hashCode(),
                            title = "Scheduled Beam Fault • ${scheduled.conversationTitle}",
                            body = err.message ?: "Tap to retry in Beam.",
                            conversationId = scheduled.conversationId,
                            scheduledId = scheduledId
                        )
                        Result.failure()
                    }
                )
            }

            ChannelType.MESSENGER -> {
                val cfg = integrationDao.getConfig(ChannelType.MESSENGER.name)
                val targetPsid = scheduled.externalTargetId.ifBlank { cfg?.targetChannelId.orEmpty() }
                val pageToken = cfg?.primarySecretOrUrl.orEmpty()
                if (pageToken.isNotBlank() && targetPsid.isNotBlank() && scheduled.attachments.isEmpty()) {
                    val result = container.messengerBridge.sendGraphMessage(
                        pageAccessToken = pageToken,
                        recipientPsid = targetPsid,
                        text = scheduled.body
                    )
                    result.fold(
                        onSuccess = { remoteId ->
                            val now = System.currentTimeMillis()
                            messageDao.insertMessage(
                                MessageEntity(
                                    id = UUID.randomUUID().toString(),
                                    conversationId = scheduled.conversationId,
                                    senderName = "You",
                                    isFromMe = true,
                                    body = scheduled.body,
                                    channelType = ChannelType.MESSENGER,
                                    attachmentsJson = scheduled.attachmentsJson,
                                    timestamp = now,
                                    status = MessageDeliveryStatus.DELIVERED,
                                    externalMessageId = remoteId
                                )
                            )
                            conversationDao.updateLastMessage(
                                conversationId = scheduled.conversationId,
                                preview = scheduled.body,
                                timestamp = now
                            )
                            scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.SENT, null)
                            soundPlayer.playSendSound()
                            BeamNotificationHelper.showScheduledNotification(
                                context = applicationContext,
                                notificationId = scheduledId.hashCode(),
                                title = "Messenger Beam Sent • ${scheduled.conversationTitle}",
                                body = scheduled.body,
                                conversationId = scheduled.conversationId,
                                scheduledId = scheduledId
                            )
                            Result.success()
                        },
                        onFailure = { err ->
                            soundPlayer.playErrorSound()
                            scheduledDao.updateStatus(
                                scheduledId,
                                ScheduledBeamStatus.AWAITING_HANDOFF,
                                err.message
                            )
                            BeamNotificationHelper.showScheduledNotification(
                                context = applicationContext,
                                notificationId = scheduledId.hashCode(),
                                title = "Messenger Beam Ready • ${scheduled.conversationTitle}",
                                body = "Tap to dispatch: ${scheduled.body}",
                                conversationId = scheduled.conversationId,
                                scheduledId = scheduledId
                            )
                            Result.success()
                        }
                    )
                } else {
                    scheduledDao.updateStatus(scheduledId, ScheduledBeamStatus.AWAITING_HANDOFF, null)
                    BeamNotificationHelper.showScheduledNotification(
                        context = applicationContext,
                        notificationId = scheduledId.hashCode(),
                        title = "Messenger Beam Ready • ${scheduled.conversationTitle}",
                        body = "Tap to launch Messenger dispatch: ${scheduled.body.ifBlank { "Attachment ready" }}",
                        conversationId = scheduled.conversationId,
                        scheduledId = scheduledId
                    )
                    Result.success()
                }
            }
        }
    }

    companion object {
        const val KEY_SCHEDULED_ID = "scheduled_id"
    }
}
