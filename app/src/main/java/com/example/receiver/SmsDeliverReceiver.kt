package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.BeamApplication
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.PermissionHelper
import com.example.data.local.BeamJson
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

class SmsDeliverReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val isDefault = PermissionHelper.isDefaultSmsApp(context)

        // When Beam is the default SMS app, process SMS_DELIVER only (avoid duplicate with SMS_RECEIVED).
        if (action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION && isDefault) return
        if (action != Telephony.Sms.Intents.SMS_DELIVER_ACTION &&
            action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION
        ) {
            return
        }

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (messages.isNullOrEmpty()) return

        val grouped = linkedMapOf<String, StringBuilder>()
        var latestTimestamp = System.currentTimeMillis()
        for (sms in messages) {
            val sender = sms.displayOriginatingAddress?.trim().orEmpty().ifBlank { "Unknown" }
            val part = sms.displayMessageBody.orEmpty()
            latestTimestamp = sms.timestampMillis.takeIf { it > 0L } ?: latestTimestamp
            grouped.getOrPut(sender) { StringBuilder() }.append(part)
        }

        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = app.container.database
                val convDao = db.conversationDao()
                val msgDao = db.messageDao()
                val allConversations = convDao.getAllConversationsOnce()

                grouped.forEach { (sender, bodyBuilder) ->
                    val body = bodyBuilder.toString().trim()
                    if (body.isNotEmpty()) {
                        val normalizedSender = normalizePhone(sender)
                        val existingConv = allConversations.firstOrNull { conv ->
                            (conv.channelType == ChannelType.SMS ||
                                conv.channelType == ChannelType.MMS ||
                                conv.channelType == ChannelType.RCS) &&
                                conv.recipients.any { normalizePhone(it.address) == normalizedSender }
                        }

                        val convId = existingConv?.id ?: UUID.randomUUID().toString()
                        if (existingConv == null) {
                            convDao.upsertConversation(
                                ConversationEntity(
                                    id = convId,
                                    title = sender,
                                    isGroup = false,
                                    channelType = ChannelType.SMS,
                                    recipientsJson = BeamJson.encodeRecipients(
                                        listOf(RecipientInfo(name = sender, address = sender))
                                    ),
                                    lastMessagePreview = body,
                                    lastMessageTimestamp = latestTimestamp,
                                    unreadCount = 1
                                )
                            )
                        } else {
                            convDao.updateIncomingLastMessage(convId, body, latestTimestamp)
                        }

                        if (!msgDao.existsNearDuplicate(convId, body, latestTimestamp)) {
                            msgDao.insertMessage(
                                MessageEntity(
                                    id = UUID.randomUUID().toString(),
                                    conversationId = convId,
                                    senderName = sender,
                                    isFromMe = false,
                                    body = body,
                                    channelType = existingConv?.channelType ?: ChannelType.SMS,
                                    timestamp = latestTimestamp,
                                    status = MessageDeliveryStatus.DELIVERED
                                )
                            )
                            DirectSmsDispatcher.writeIncomingSmsToSystemProvider(
                                context = context,
                                address = sender,
                                body = body,
                                timestamp = latestTimestamp
                            )
                            if (BeamNotificationHelper.shouldPlaySynthOnIncomingNotification()) {
                                app.container.soundPlayer.playReceiveSound()
                            }
                            BeamNotificationHelper.showIncomingMessageNotification(
                                context = context,
                                notificationId = convId.hashCode(),
                                title = sender,
                                body = body,
                                conversationId = convId
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun normalizePhone(raw: String): String =
        raw.filter { it.isDigit() }.takeLast(10).ifEmpty { raw.trim().lowercase() }
}
