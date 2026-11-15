package com.example.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.BeamApplication
import com.example.model.MessageDeliveryStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID) ?: return
        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val msgDao = app.container.database.messageDao()
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        if (resultCode == Activity.RESULT_OK) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.SENT)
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
    }
}
