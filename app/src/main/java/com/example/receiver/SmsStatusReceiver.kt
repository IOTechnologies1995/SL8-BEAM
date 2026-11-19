package com.example.receiver

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telephony.SmsManager
import com.example.BeamApplication
import com.example.data.dispatch.DirectSmsDispatcher
import com.example.data.dispatch.MmsPduParser
import com.example.data.local.BeamJson
import com.example.data.local.ContactDirectoryHelper
import com.example.model.MessageDeliveryStatus
import com.example.model.RecipientInfo
import com.example.worker.BeamNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class SmsStatusReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val messageId = intent.getStringExtra(EXTRA_MESSAGE_ID) ?: return
        val conversationId = intent.getStringExtra(EXTRA_CONVERSATION_ID).orEmpty()
        val address = intent.getStringExtra(EXTRA_RECIPIENT_ADDRESS).orEmpty()
        val senderName = intent.getStringExtra(EXTRA_SENDER_NAME).orEmpty()
        val body = intent.getStringExtra(EXTRA_MESSAGE_BODY).orEmpty()
        val retryCount = intent.getIntExtra(EXTRA_RETRY_COUNT, 0)
        val radioErrorCode = intent.getIntExtra("errorCode", -1)
        // CRITICAL: Read resultCode synchronously BEFORE calling goAsync(), because
        // BroadcastReceiver.goAsync() nulls mPendingResult and causes subsequent
        // getResultCode() / resultCode reads to return 0 (RESULT_CANCELED).
        val effectiveResultCode = resultCode
        val app = context.applicationContext as? BeamApplication ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = app.container.database
                val msgDao = db.messageDao()
                val convDao = db.conversationDao()
                val contactDao = db.contactLinkDao()

                when (action) {
                    ACTION_SMS_SENT -> {
                        if (isSentSuccess(effectiveResultCode, radioErrorCode)) {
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
                                    ?: describeSmsFault(effectiveResultCode, radioErrorCode)
                                msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, detail)
                                app.container.soundPlayer.playErrorSound()
                            }
                        } else {
                            val detail = describeSmsFault(effectiveResultCode, radioErrorCode)
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, detail)
                            app.container.soundPlayer.playErrorSound()
                        }
                    }

                    ACTION_SMS_DELIVERED -> {
                        if (effectiveResultCode == Activity.RESULT_OK || effectiveResultCode == 0) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.DELIVERED, "")
                        }
                    }

                    ACTION_MMS_SENT -> {
                        runCatching {
                            File(context.filesDir, "mms_out/send_$messageId.pdu").delete()
                        }
                        if (isSentSuccess(effectiveResultCode, radioErrorCode)) {
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.SENT, "")
                        } else {
                            val detail = describeMmsFault(effectiveResultCode, radioErrorCode)
                            msgDao.updateMessageStatus(messageId, MessageDeliveryStatus.FAILED, detail)
                            app.container.soundPlayer.playErrorSound()
                        }
                    }

                    ACTION_MMS_DOWNLOADED -> {
                        val pduFile = File(context.filesDir, "mms_in/download_$messageId.pdu")
                        val pduBytes = runCatching {
                            if (pduFile.exists() && pduFile.length() > 0L) pduFile.readBytes() else null
                        }.getOrNull()
                        runCatching { pduFile.delete() }

                        if (pduBytes != null && pduBytes.isNotEmpty() &&
                            (isSentSuccess(effectiveResultCode, radioErrorCode) || effectiveResultCode == Activity.RESULT_OK)
                        ) {
                            val parsed = MmsPduParser.parseRetrieveConfAndSaveMedia(
                                context = context.applicationContext,
                                messageId = messageId,
                                pdu = pduBytes
                            )
                            val finalBody = buildString {
                                if (parsed.subject.isNotBlank() &&
                                    !parsed.textBody.startsWith(parsed.subject, ignoreCase = true)
                                ) {
                                    append(parsed.subject)
                                }
                                if (parsed.textBody.isNotBlank()) {
                                    if (isNotEmpty()) append("\n")
                                    append(parsed.textBody)
                                }
                            }.trim()

                            val hasContent = finalBody.isNotBlank() || parsed.attachments.isNotEmpty()
                            if (hasContent) {
                                msgDao.updateMessageContentAndAttachments(
                                    messageId = messageId,
                                    body = finalBody,
                                    attachmentsJson = BeamJson.encodeAttachments(parsed.attachments),
                                    status = MessageDeliveryStatus.DELIVERED,
                                    statusDetail = ""
                                )

                                var effectiveDisplayName = senderName.ifBlank { address.ifBlank { "MMS" } }
                                val targetConvId = conversationId.ifBlank {
                                    msgDao.getMessageById(messageId)?.conversationId.orEmpty()
                                }
                                val now = System.currentTimeMillis()
                                val previewText = MmsDeliverReceiver.buildMediaPreviewSummary(
                                    finalBody,
                                    parsed.attachments
                                )

                                if (targetConvId.isNotBlank()) {
                                    // Upgrade sender/thread title if M-Retrieve.conf revealed the real phone number
                                    val discoveredAddr = parsed.fromAddress?.takeIf { it.isNotBlank() }
                                    if (discoveredAddr != null) {
                                        val resolved = ContactDirectoryHelper.resolveAndCacheContactName(
                                            context = context.applicationContext,
                                            contactLinkDao = contactDao,
                                            address = discoveredAddr
                                        )
                                        val existingConv = convDao.getConversationById(targetConvId)
                                        if (existingConv != null && !existingConv.isGroup &&
                                            (existingConv.title == "MMS Carrier" ||
                                                !ContactDirectoryHelper.isMeaningfulContactName(existingConv.title, discoveredAddr))
                                        ) {
                                            convDao.updateTitleAndRecipients(
                                                conversationId = targetConvId,
                                                title = resolved,
                                                recipientsJson = BeamJson.encodeRecipients(
                                                    listOf(RecipientInfo(resolved, discoveredAddr))
                                                ),
                                                isGroup = false
                                            )
                                            msgDao.updateIncomingSenderName(targetConvId, resolved)
                                        }
                                        effectiveDisplayName = resolved
                                    }
                                    convDao.updateLastMessage(targetConvId, previewText, now)
                                }

                                runCatching {
                                    if (BeamNotificationHelper.shouldPlaySynthOnIncomingNotification()) {
                                        app.container.soundPlayer.playReceiveSound()
                                    }
                                    if (targetConvId.isNotBlank()) {
                                        BeamNotificationHelper.showIncomingMessageNotification(
                                            context = context.applicationContext,
                                            notificationId = targetConvId.hashCode(),
                                            title = effectiveDisplayName,
                                            body = previewText,
                                            conversationId = targetConvId
                                        )
                                    }
                                }
                            } else {
                                msgDao.updateMessageContentAndAttachments(
                                    messageId = messageId,
                                    body = "MMS received (no viewable media parts)",
                                    attachmentsJson = "[]",
                                    status = MessageDeliveryStatus.FAILED,
                                    statusDetail = "Empty MMS payload (${parsed.rawPartCount} parts) — tap RETRY"
                                )
                                app.container.soundPlayer.playErrorSound()
                            }
                        } else {
                            val detail = describeMmsFault(effectiveResultCode, radioErrorCode)
                            msgDao.updateMessageContentAndAttachments(
                                messageId = messageId,
                                body = "MMS photo/video download failed",
                                attachmentsJson = "[]",
                                status = MessageDeliveryStatus.FAILED,
                                statusDetail = "$detail — tap RETRY to download"
                            )
                            val targetConvId = conversationId.ifBlank {
                                msgDao.getMessageById(messageId)?.conversationId.orEmpty()
                            }
                            if (targetConvId.isNotBlank()) {
                                convDao.updateLastMessage(
                                    targetConvId,
                                    "MMS download failed — tap to retry",
                                    System.currentTimeMillis()
                                )
                            }
                            app.container.soundPlayer.playErrorSound()
                        }
                    }
                }
            } finally {
                pendingResult?.finish()
            }
        }
    }

    companion object {
        const val ACTION_SMS_SENT = "com.example.receiver.ACTION_SMS_SENT"
        const val ACTION_SMS_DELIVERED = "com.example.receiver.ACTION_SMS_DELIVERED"
        const val ACTION_MMS_SENT = "com.example.receiver.ACTION_MMS_SENT"
        const val ACTION_MMS_DOWNLOADED = "com.example.receiver.ACTION_MMS_DOWNLOADED"
        const val EXTRA_MESSAGE_ID = "extra_message_id"
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
        const val EXTRA_RECIPIENT_ADDRESS = "extra_recipient_address"
        const val EXTRA_SENDER_NAME = "extra_sender_name"
        const val EXTRA_MESSAGE_BODY = "extra_message_body"
        const val EXTRA_RETRY_COUNT = "extra_retry_count"
        const val EXTRA_MMS_CONTENT_LOCATION = "extra_mms_content_location"
        const val EXTRA_MMS_TRANSACTION_ID = "extra_mms_transaction_id"

        fun describeMmsFault(resultCode: Int, radioErrorCode: Int): String {
            val base = when (resultCode) {
                SmsManager.MMS_ERROR_UNSPECIFIED -> "Carrier MMS unspecified failure"
                SmsManager.MMS_ERROR_INVALID_APN -> "Carrier MMS APN configuration invalid"
                SmsManager.MMS_ERROR_UNABLE_CONNECT_MMS -> "Unable to connect to carrier MMS MMSC"
                SmsManager.MMS_ERROR_HTTP_FAILURE -> "Carrier MMS HTTP upload failed"
                SmsManager.MMS_ERROR_IO_ERROR -> "Carrier MMS PDU I/O error"
                SmsManager.MMS_ERROR_RETRY -> "Carrier MMS busy — tap retry"
                SmsManager.MMS_ERROR_CONFIGURATION_ERROR -> "Carrier MMS configuration error"
                SmsManager.MMS_ERROR_NO_DATA_NETWORK -> "Mobile data required for MMS"
                else -> describeSmsFault(resultCode, radioErrorCode)
            }
            return if (radioErrorCode >= 0 && !base.contains("err $radioErrorCode")) {
                "$base (err $radioErrorCode)"
            } else {
                base
            }
        }

        /**
         * SmsManager documents all failure codes as positive integers >= 1 (or attaches
         * a non-negative "errorCode" extra). Some carrier/IMS stacks invoke sentIntent.send()
         * with code 0 (PendingIntent default / RESULT_ERROR_NONE) when transmission succeeds.
         */
        fun isSentSuccess(resultCode: Int, radioErrorCode: Int): Boolean {
            if (resultCode == Activity.RESULT_OK) return true
            return resultCode == 0 && radioErrorCode < 0
        }

        fun describeSmsFault(resultCode: Int, radioErrorCode: Int): String {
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
    }
}
