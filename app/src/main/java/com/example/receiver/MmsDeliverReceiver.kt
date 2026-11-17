package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.example.BeamApplication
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
        val extractedSender = extractPlmnAddress(pduBytes) ?: "MMS Carrier"
        val previewText = "Incoming MMS multimedia payload"
        val now = System.currentTimeMillis()

        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = app.container.database
                val convDao = db.conversationDao()
                val msgDao = db.messageDao()
                val contactDao = db.contactLinkDao()
                val senderKey = ContactDirectoryHelper.normalizePhoneKey(extractedSender)

                val existingConv = convDao.getAllConversationsOnce().firstOrNull { conv ->
                    !conv.isGroup &&
                        (conv.channelType == ChannelType.MMS ||
                            conv.channelType == ChannelType.SMS ||
                            conv.channelType == ChannelType.RCS) &&
                        conv.recipients.any {
                            ContactDirectoryHelper.normalizePhoneKey(it.address) == senderKey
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
                            lastMessageTimestamp = now,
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
                    convDao.updateIncomingLastMessage(convId, previewText, now)
                }

                msgDao.insertMessage(
                    MessageEntity(
                        id = UUID.randomUUID().toString(),
                        conversationId = convId,
                        senderName = resolvedName,
                        isFromMe = false,
                        body = previewText,
                        channelType = existingConv?.channelType ?: ChannelType.MMS,
                        timestamp = now,
                        status = MessageDeliveryStatus.DELIVERED
                    )
                )
                if (BeamNotificationHelper.shouldPlaySynthOnIncomingNotification()) {
                    app.container.soundPlayer.playReceiveSound()
                }
                BeamNotificationHelper.showIncomingMessageNotification(
                    context = context,
                    notificationId = convId.hashCode(),
                    title = "MMS • $resolvedName",
                    body = previewText,
                    conversationId = convId
                )
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun extractPlmnAddress(pdu: ByteArray?): String? {
        if (pdu == null || pdu.isEmpty()) return null
        val text = String(pdu, Charsets.ISO_8859_1)
        val match = Regex("(\\+?\\d{7,15})/TYPE=PLMN").find(text)
        return match?.groupValues?.getOrNull(1)
    }
}
