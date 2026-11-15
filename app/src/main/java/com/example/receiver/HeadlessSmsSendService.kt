package com.example.receiver

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.telephony.TelephonyManager
import com.example.BeamApplication
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.local.BeamJson
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.model.ChannelType
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.UUID

class HeadlessSmsSendService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == TelephonyManager.ACTION_RESPOND_VIA_MESSAGE) {
            val destination = intent.data?.schemeSpecificPart?.substringBefore('?')?.trim().orEmpty()
            val messageBody = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().trim()

            if (destination.isNotBlank() && messageBody.isNotBlank()) {
                val app = applicationContext as? BeamApplication
                if (app != null) {
                    val recipients = destination.split(",", ";")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                        .map { RecipientInfo(name = it, address = it) }

                    CoroutineScope(Dispatchers.IO).launch {
                        val messageId = UUID.randomUUID().toString()
                        val db = app.container.database
                        val convDao = db.conversationDao()
                        val msgDao = db.messageDao()
                        val convId = UUID.randomUUID().toString()
                        val now = System.currentTimeMillis()
                        convDao.upsertConversation(
                            ConversationEntity(
                                id = convId,
                                title = recipients.joinToString(", ") { it.address },
                                isGroup = recipients.size > 1,
                                channelType = ChannelType.SMS,
                                recipientsJson = BeamJson.encodeRecipients(recipients),
                                lastMessagePreview = messageBody,
                                lastMessageTimestamp = now
                            )
                        )
                        msgDao.insertMessage(
                            MessageEntity(
                                id = messageId,
                                conversationId = convId,
                                senderName = "You",
                                isFromMe = true,
                                body = messageBody,
                                channelType = ChannelType.SMS,
                                timestamp = now,
                                status = MessageDeliveryStatus.SENDING
                            )
                        )
                        val res = DirectSmsDispatcher.sendDirectSms(
                            context = applicationContext,
                            messageId = messageId,
                            recipients = recipients,
                            body = messageBody
                        )
                        if (res.isSuccess) {
                            app.container.soundPlayer.playSendSound()
                        } else {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED)
                            app.container.soundPlayer.playErrorSound()
                        }
                        stopSelf(startId)
                    }
                    return START_NOT_STICKY
                }
            }
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
