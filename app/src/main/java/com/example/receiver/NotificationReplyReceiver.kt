package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.example.BeamApplication
import com.example.worker.BeamNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationReplyReceiver : BroadcastReceiver() {

    data class ReplyPayload(
        val conversationId: String,
        val notificationId: Int,
        val replyText: String,
        val senderTitle: String
    )

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val app = context.applicationContext as? BeamApplication ?: return

        when (action) {
            BeamNotificationHelper.ACTION_MARK_READ -> {
                val conversationId = intent.getStringExtra(BeamNotificationHelper.EXTRA_CONVERSATION_ID).orEmpty()
                val notificationId = intent.getIntExtra(
                    BeamNotificationHelper.EXTRA_NOTIFICATION_ID,
                    conversationId.hashCode()
                )
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        if (conversationId.isNotBlank() &&
                            conversationId != BeamNotificationHelper.TEST_CONVERSATION_ID
                        ) {
                            app.container.repository.markConversationRead(conversationId)
                        }
                        BeamNotificationHelper.cancelNotification(context, notificationId)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            BeamNotificationHelper.ACTION_QUICK_REPLY -> {
                // CRITICAL: Read RemoteInput synchronously BEFORE goAsync() clears PendingResult.
                val payload = extractReplyInput(intent) ?: return
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        handleQuickReply(app, context.applicationContext, payload)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        fun extractReplyInput(intent: Intent): ReplyPayload? {
            val replyText = RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(BeamNotificationHelper.KEY_TEXT_REPLY)
                ?.toString()
                ?.trim()
                .orEmpty()
            val conversationId = intent.getStringExtra(BeamNotificationHelper.EXTRA_CONVERSATION_ID)
                ?.trim()
                .orEmpty()
            if (replyText.isEmpty() || conversationId.isEmpty()) return null
            val notificationId = intent.getIntExtra(
                BeamNotificationHelper.EXTRA_NOTIFICATION_ID,
                conversationId.hashCode()
            )
            val senderTitle = intent.getStringExtra(BeamNotificationHelper.EXTRA_SENDER_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: "BEAM"
            return ReplyPayload(
                conversationId = conversationId,
                notificationId = notificationId,
                replyText = replyText,
                senderTitle = senderTitle
            )
        }

        suspend fun handleQuickReply(
            app: BeamApplication,
            context: Context,
            payload: ReplyPayload
        ) {
            val repo = app.container.repository
            if (payload.conversationId == BeamNotificationHelper.TEST_CONVERSATION_ID) {
                app.container.soundPlayer.playSendSound()
                BeamNotificationHelper.showQuickReplyOutcomeNotification(
                    context = context,
                    notificationId = payload.notificationId,
                    title = "BEAM Quick Reply Verified",
                    statusLine = "Test inline reply dispatched: \"${payload.replyText}\"",
                    conversationId = payload.conversationId,
                    replyText = payload.replyText,
                    isError = false
                )
                return
            }

            val conversation = repo.getConversationById(payload.conversationId)
            if (conversation == null) {
                BeamNotificationHelper.cancelNotification(context, payload.notificationId)
                return
            }

            repo.markConversationRead(conversation.id)
            val sendRes = repo.sendMessage(
                conversation = conversation,
                body = payload.replyText,
                attachments = emptyList()
            )
            if (sendRes.isSuccess) {
                app.container.soundPlayer.playSendSound()
                BeamNotificationHelper.showQuickReplyOutcomeNotification(
                    context = context,
                    notificationId = payload.notificationId,
                    title = conversation.title,
                    statusLine = "Replied via ${conversation.channelType.protocolTag}",
                    conversationId = conversation.id,
                    replyText = payload.replyText,
                    isError = false
                )
            } else {
                app.container.soundPlayer.playErrorSound()
                val errMsg = sendRes.exceptionOrNull()?.message ?: "Quick reply failed"
                BeamNotificationHelper.showQuickReplyOutcomeNotification(
                    context = context,
                    notificationId = payload.notificationId,
                    title = conversation.title,
                    statusLine = errMsg,
                    conversationId = conversation.id,
                    replyText = payload.replyText,
                    isError = true
                )
            }
        }
    }
}
