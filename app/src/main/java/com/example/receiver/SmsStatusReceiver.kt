package com.example.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.BeamApplication
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID) ?: return
        val address = intent.getStringExtra(EXTRA_RECIPIENT_ADDRESS).orEmpty()
        val body = intent.getStringExtra(EXTRA_MESSAGE_BODY).orEmpty()
        val retryCount = intent.getIntExtra(EXTRA_RETRY_COUNT, 0)
        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val msgDao = app.container.database.messageDao()
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        if (resultCode == Activity.RESULT_OK) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.SENT)
                        } else if (retryCount < 1 && address.isNotBlank() && body.isNotBlank()) {
                            // Automatic silent retry on first-attempt transient radio/SIM handoff failure
                            delay(650L)
                            val retryRes = DirectSmsDispatcher.sendDirectSms(
                                context = context.applicationContext,
                                messageId = messageId,
                                recipients = listOf(RecipientInfo(address, address)),
                                body = body,
                                retryCount = retryCount + 1
                            )
                            if (retryRes.isFailure) {
                                msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED)
                                app.container.soundPlayer.playErrorSound()
                            }
                        } else {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED)
                            app.container.soundPlayer.playErrorSound()
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (resultCode == Activity.RESULT_OK) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.DELIVERED)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.example.receiver.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.example.receiver.ACTION_SMS_DELIVERED"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_RECIPIENT_ADDRESS = "extra_recipient_address"
        const val EXTRA_MESSAGE_BODY = "extra_message_body"
        const val EXTRA_RETRY_COUNT = "extra_retry_count"
    }
}
