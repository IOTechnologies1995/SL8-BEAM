package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.BeamApplication
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.MmsPduParser
import com.example.data.local.BeamJson
import com.example.data.local.ContactDirectoryHelper
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.model.ChannelType
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import com.example.worker.BeamNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class MmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.WAP_PUSH_DELIVER_ACTION) return
        val pduBytes = intent.getByteArrayExtra("data")
        val now = System.currentTimeMillis()
        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = app.container.database
                val convDao = db.conversationDao()
                val msgDao = db.messageDao()
                val contactDao = db.contactLinkDao()

                val notif = MmsPduParser.parseNotificationInd(pduBytes)
                val messageId = UUID.randomUUID().toString()

                // Handle direct M-Retrieve.conf push if carrier/emulator delivered full payload inline
                val inlineRetrieve = if (
                    pduBytes != null &&
                    notif.messageType == MmsPduParser.MESSAGE_TYPE_RETRIEVE_CONF
                ) {
                    MmsPduParser.parseRetrieveConfAndSaveMedia(context, messageId, pduBytes)
                } else {
                    null
                }

                val ownPhoneKey = DirectSmsDispatcher.getOwnPhoneNumberKey(context)
                val inlinePeers = inlineRetrieve?.distinctPeerAddresses(
                    ownPhoneKey = ownPhoneKey,
                    normalizeKey = ContactDirectoryHelper::normalizePhoneKey
                ).orEmpty()

                val extractedSender = inlineRetrieve?.fromAddress?.takeIf { it.isNotBlank() }
                    ?: notif.fromAddress?.takeIf { it.isNotBlank() }
                    ?: "MMS Carrier"
                val senderKey = ContactDirectoryHelper.normalizePhoneKey(extractedSender)
                val isInlineGroup = inlinePeers.size > 1

                val allConversations = convDao.getAllConversationsOnce()
                val existingConv = if (isInlineGroup) {
                    val peerKeySet = inlinePeers.map { ContactDirectoryHelper.normalizePhoneKey(it) }.toSet()
                    allConversations.firstOrNull { conv ->
                        conv.isGroup &&
                            (conv.channelType == ChannelType.MMS ||
                                conv.channelType == ChannelType.SMS ||
                                conv.channelType == ChannelType.RCS) &&
                            conv.recipients.map { ContactDirectoryHelper.normalizePhoneKey(it.address) }.toSet() == peerKeySet
                    }
                } else {
                    allConversations.firstOrNull { conv ->
                        !conv.isGroup &&
                            (conv.channelType == ChannelType.MMS ||
                                conv.channelType == ChannelType.SMS ||
                                conv.channelType == ChannelType.RCS) &&
                            conv.recipients.any {
                                ContactDirectoryHelper.normalizePhoneKey(it.address) == senderKey
                            }
                    }
                }

                val existingCandidateName = existingConv?.recipients
                    ?.firstOrNull { ContactDirectoryHelper.normalizePhoneKey(it.address) == senderKey }
                    ?.name
                    ?.takeIf { ContactDirectoryHelper.isMeaningfulContactName(it, extractedSender) }
                    ?: existingConv?.title?.takeIf {
                        !existingConv.isGroup && ContactDirectoryHelper.isMeaningfulContactName(it, extractedSender)
                    }
                val resolvedName = ContactDirectoryHelper.resolveAndCacheContactName(
                    context = context,
                    contactLinkDao = contactDao,
                    address = extractedSender,
                    preferredName = existingCandidateName
                )

                val convId = existingConv?.id ?: UUID.randomUUID().toString()

                // Case 1: Inline M-Retrieve.conf already contains photos/videos/text
                if (inlineRetrieve != null && (inlineRetrieve.attachments.isNotEmpty() || inlineRetrieve.textBody.isNotBlank())) {
                    val finalBody = buildString {
                        if (inlineRetrieve.subject.isNotBlank()) append(inlineRetrieve.subject)
                        if (inlineRetrieve.textBody.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(inlineRetrieve.textBody)
                        }
                    }.trim()
                    val previewText = buildMediaPreviewSummary(finalBody, inlineRetrieve.attachments)
                    if (isInlineGroup) {
                        val resolvedPeers = inlinePeers.map { addr ->
                            val name = ContactDirectoryHelper.resolveAndCacheContactName(
                                context = context,
                                contactLinkDao = contactDao,
                                address = addr
                            )
                            RecipientInfo(name, addr)
                        }
                        if (existingConv == null) {
                            convDao.upsertConversation(
                                ConversationEntity(
                                    id = convId,
                                    title = resolvedPeers.joinToString(", ") { it.name },
                                    isGroup = true,
                                    channelType = ChannelType.MMS,
                                    recipientsJson = BeamJson.encodeRecipients(resolvedPeers),
                                    lastMessagePreview = "$resolvedName: $previewText",
                                    lastMessageTimestamp = now,
                                    unreadCount = 1
                                )
                            )
                        } else {
                            convDao.updateIncomingLastMessage(convId, "$resolvedName: $previewText", now)
                        }
                    } else {
                        upsertOrUpdateConversation(
                            convDao = convDao,
                            msgDao = msgDao,
                            existingConv = existingConv,
                            convId = convId,
                            extractedSender = extractedSender,
                            resolvedName = resolvedName,
                            previewText = previewText,
                            timestamp = now
                        )
                    }
                    msgDao.insertMessage(
                        MessageEntity(
                            id = messageId,
                            conversationId = convId,
                            senderName = resolvedName,
                            isFromMe = false,
                            subject = inlineRetrieve.subject,
                            body = finalBody,
                            channelType = existingConv?.channelType ?: ChannelType.MMS,
                            attachmentsJson = BeamJson.encodeAttachments(inlineRetrieve.attachments),
                            timestamp = now,
                            status = MessageDeliveryStatus.DELIVERED
                        )
                    )
                    val notifTitle = if (isInlineGroup) {
                        existingConv?.title ?: inlinePeers.size.let { "Group ($it)" }
                    } else {
                        resolvedName
                    }
                    val notifBody = if (isInlineGroup) "$resolvedName: $previewText" else previewText
                    notifyIncoming(app, context, convId, notifTitle, notifBody)
                    return@launch
                }

                // Case 2: Standard M-Notification.ind with carrier MMSC Content-Location URL
                if (notif.contentLocation.isNotBlank()) {
                    val downloadingPreview = notif.subject.ifBlank { "Downloading MMS media..." }
                    upsertOrUpdateConversation(
                        convDao = convDao,
                        msgDao = msgDao,
                        existingConv = existingConv,
                        convId = convId,
                        extractedSender = extractedSender,
                        resolvedName = resolvedName,
                        previewText = downloadingPreview,
                        timestamp = now
                    )
                    msgDao.insertMessage(
                        MessageEntity(
                            id = messageId,
                            conversationId = convId,
                            senderName = resolvedName,
                            isFromMe = false,
                            subject = notif.subject,
                            body = notif.subject.ifBlank { "Downloading MMS media..." },
                            channelType = existingConv?.channelType ?: ChannelType.MMS,
                            attachmentsJson = "[]",
                            timestamp = now,
                            status = MessageDeliveryStatus.SENDING,
                            statusDetail = "Retrieving photo/video from carrier MMSC",
                            externalMessageId = "mms-loc:${notif.contentLocation}"
                        )
                    )

                    val downloadRes = DirectSmsDispatcher.downloadIncomingMms(
                        context = context.applicationContext,
                        messageId = messageId,
                        conversationId = convId,
                        senderAddress = extractedSender,
                        senderName = resolvedName,
                        contentLocation = notif.contentLocation,
                        transactionId = notif.transactionId
                    )
                    if (downloadRes.isFailure) {
                        val reason = downloadRes.exceptionOrNull()?.message ?: "Unable to start MMS download"
                        msgDao.updateMessageContentAndAttachments(
                            messageId = messageId,
                            body = notif.subject.ifBlank { "MMS media failed to load" },
                            attachmentsJson = "[]",
                            status = MessageDeliveryStatus.FAILED,
                            statusDetail = "$reason — tap RETRY to download"
                        )
                        convDao.updateLastMessage(convId, "MMS download paused — tap to retry", now)
                        notifyIncoming(app, context, convId, resolvedName, "New MMS — tap to download")
                    }
                    return@launch
                }

                // Case 3: No content-location URL found in push -> fallback check device MMS store
                val fallbackPreview = notif.subject.ifBlank { "MMS media unavailable — tap Sync to load" }
                upsertOrUpdateConversation(
                    convDao = convDao,
                    msgDao = msgDao,
                    existingConv = existingConv,
                    convId = convId,
                    extractedSender = extractedSender,
                    resolvedName = resolvedName,
                    previewText = fallbackPreview,
                    timestamp = now
                )
                msgDao.insertMessage(
                    MessageEntity(
                        id = messageId,
                        conversationId = convId,
                        senderName = resolvedName,
                        isFromMe = false,
                        subject = notif.subject,
                        body = fallbackPreview,
                        channelType = existingConv?.channelType ?: ChannelType.MMS,
                        attachmentsJson = "[]",
                        timestamp = now,
                        status = MessageDeliveryStatus.FAILED,
                        statusDetail = "Carrier push lacked an MMS download URL"
                    )
                )
                notifyIncoming(app, context, convId, resolvedName, fallbackPreview)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun upsertOrUpdateConversation(
        convDao: com.example.data.local.ConversationDao,
        msgDao: com.example.data.local.MessageDao,
        existingConv: ConversationEntity?,
        convId: String,
        extractedSender: String,
        resolvedName: String,
        previewText: String,
        timestamp: Long
    ) {
        if (existingConv == null) {
            convDao.upsertConversation(
                ConversationEntity(
                    id = convId,
                    title = resolvedName,
                    isGroup = false,
                    channelType = ChannelType.MMS,
                    recipientsJson = BeamJson.encodeRecipients(
                        listOf(RecipientInfo(resolvedName, extractedSender))
                    ),
                    lastMessagePreview = previewText,
                    lastMessageTimestamp = timestamp,
                    unreadCount = 1
                )
            )
        } else {
            if (ContactDirectoryHelper.isMeaningfulContactName(resolvedName, extractedSender) &&
                !ContactDirectoryHelper.isMeaningfulContactName(existingConv.title, extractedSender)
            ) {
                convDao.updateTitleAndRecipients(
                    conversationId = convId,
                    title = resolvedName,
                    recipientsJson = BeamJson.encodeRecipients(
                        listOf(RecipientInfo(resolvedName, extractedSender))
                    ),
                    isGroup = false
                )
                msgDao.updateIncomingSenderName(convId, resolvedName)
            }
            convDao.updateIncomingLastMessage(convId, previewText, timestamp)
        }
    }

    private fun notifyIncoming(
        app: BeamApplication,
        context: Context,
        convId: String,
        resolvedName: String,
        previewText: String
    ) {
        if (BeamNotificationHelper.shouldPlaySynthOnIncomingNotification()) {
            app.container.soundPlayer.playReceiveSound()
        }
        BeamNotificationHelper.showIncomingMessageNotification(
            context = context,
            notificationId = convId.hashCode(),
            title = resolvedName,
            body = previewText,
            conversationId = convId
        )
    }

    companion object {
        fun buildMediaPreviewSummary(
            body: String,
            attachments: List<com.example.model.AttachmentItem>
        ): String {
            if (body.isNotBlank()) return body
            if (attachments.isEmpty()) return "MMS message"
            val photoCount = attachments.count { it.isImage }
            val videoCount = attachments.count { it.isVideo }
            return when {
                videoCount > 0 && photoCount > 0 -> "$photoCount photo(s), $videoCount video(s)"
                videoCount == 1 -> "Video attachment"
                videoCount > 1 -> "$videoCount videos"
                photoCount == 1 -> "Photo attachment"
                photoCount > 1 -> "$photoCount photos"
                else -> "${attachments.size} attachment(s)"
            }
        }
    }
}
