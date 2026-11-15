package com.example.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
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
        val radioErrorCode = intent.getIntExtra("errorCode", -1)
        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val msgDao = app.container.database.messageDao()
                when (intent.action) {
                    ACTION_SMS_SENT -> {
                        if (resultCode == Activity.RESULT_OK) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.SENT, "")
                        } else if (retryCount < 1 && address.isNotBlank() && body.isNotBlank()) {
                            // Automatic silent retry on first-attempt transient radio/SIM/IMS handoff failure
                            delay(900L)
                            val retryRes = DirectSmsDispatcher.sendDirectSms(
                                context = context.applicationContext,
                                messageId = messageId,
                                recipients = listOf(RecipientInfo(address, address)),
                                body = body,
                                retryCount = retryCount + 1
                            )
                            if (retryRes.isFailure) {
                                val detail = retryRes.exceptionOrNull()?.message
                                    ?: describeSmsFault(resultCode, radioErrorCode)
                                msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, detail)
                                app.container.soundPlayer.playErrorSound()
                            }
                        } else {
                            val detail = describeSmsFault(resultCode, radioErrorCode)
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, detail)
                            app.container.soundPlayer.playErrorSound()
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (resultCode == Activity.RESULT_OK) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.DELIVERED, "")
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun describeSmsFault(resultCode: Int, radioErrorCode: Int): String {
        val base = when (resultCode) {
            SmsManager.RESULT_ERROR_GENERIC_FAILURE -> "Carrier rejected (generic failure)"
            SmsManager.RESULT_ERROR_RADIO_OFF -> "Cellular radio is off / Airplane Mode"
            SmsManager.RESULT_ERROR_NULL_PDU -> "Carrier PDU encoding error"
            SmsManager.RESULT_ERROR_NO_SERVICE -> "No cellular signal"
            SmsManager.RESULT_ERROR_LIMIT_EXCEEDED -> "Carrier SMS rate limit reached"
            SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE -> "Blocked by Fixed Dialing (FDN)"
            SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED,
            SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED -> "Shortcode not permitted"
            else -> "Carrier status code $resultCode"
        }
        return if (radioErrorCode >= 0) "$base (err $radioErrorCode)" else base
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
