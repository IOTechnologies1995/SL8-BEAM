package com.example.data.dispatch

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.model.AttachmentItem
import com.example.model.ChannelType
import com.example.model.RecipientInfo
import com.example.receiver.SmsStatusReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

data class DeviceSmsRecord(
    val systemId: String,
    val threadId: Long,
    val address: String,
    val body: String,
    val timestamp: Long,
    val isFromMe: Boolean
)

object DirectSmsDispatcher {

    private val requestCodeCounter = AtomicInteger(1000)

    suspend fun sendDirectSms(
        context: Context,
        messageId: String,
        recipients: List<RecipientInfo>,
        body: String,
        retryCount: Int = 0
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                    PackageManager.PERMISSION_GRANTED
            ) {
                "SEND_SMS permission is required. Grant SMS permissions or set Beam as Default Messaging App."
            }
            val cleanNumbers = recipients.mapNotNull { rec ->
                normalizeDestinationAddress(rec.address).takeIf { it.isNotBlank() }
            }.distinct()
            require(cleanNumbers.isNotEmpty()) { "Add at least one valid recipient phone number." }
            require(body.isNotBlank()) { "Message text cannot be empty for SMS." }

            val smsManager = getSmsManager(context)
            val parts = smsManager.divideMessage(body)

            cleanNumbers.forEach { address ->
                if (parts.size > 1) {
                    val sentList = ArrayList<PendingIntent>(parts.size).apply {
                        repeat(parts.size) { partIdx ->
                            add(
                                buildStatusPendingIntent(
                                    context = context,
                                    action = SmsStatusReceiver.ACTION_SMS_SENT,
                                    messageId = messageId,
                                    address = address,
                                    body = body,
                                    retryCount = if (partIdx == 0) retryCount else 1
                                )
                            )
                        }
                    }
                    val deliveredList = ArrayList<PendingIntent>(parts.size).apply {
                        repeat(parts.size) { partIdx ->
                            add(
                                buildStatusPendingIntent(
                                    context = context,
                                    action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                                    messageId = messageId,
                                    address = address,
                                    body = body,
                                    retryCount = if (partIdx == 0) retryCount else 1
                                )
                            )
                        }
                    }
                    smsManager.sendMultipartTextMessage(address, null, parts, sentList, deliveredList)
                } else {
                    val sentIntent = buildStatusPendingIntent(
                        context = context,
                        action = SmsStatusReceiver.ACTION_SMS_SENT,
                        messageId = messageId,
                        address = address,
                        body = body,
                        retryCount = retryCount
                    )
                    val deliveredIntent = buildStatusPendingIntent(
                        context = context,
                        action = SmsStatusReceiver.ACTION_SMS_DELIVERED,
                        messageId = messageId,
                        address = address,
                        body = body,
                        retryCount = retryCount
                    )
                    smsManager.sendTextMessage(address, null, body, sentIntent, deliveredIntent)
                }

                if (retryCount == 0 && PermissionHelper.isDefaultSmsApp(context)) {
                    writeSentSmsToSystemProvider(context, address, body)
                }
            }

            if (cleanNumbers.size > 1) {
                "Transmitted SMS to ${cleanNumbers.size} group recipients"
            } else {
                "Transmitted SMS directly via carrier radio"
            }
        }
    }

    suspend fun sendDirectMmsOrFallback(
        context: Context,
        messageId: String,
        channelType: ChannelType,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>
    ): Result<String> = withContext(Dispatchers.IO) {
        if (attachments.isEmpty() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
            PackageManager.PERMISSION_GRANTED &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        ) {
            return@withContext sendDirectSms(context, messageId, recipients, body)
        }

        runCatching {
            val cleanNumbers = recipients.mapNotNull { rec ->
                normalizeDestinationAddress(rec.address).takeIf { it.isNotBlank() }
            }.distinct()
            require(cleanNumbers.isNotEmpty()) { "Add at least one recipient phone number." }

            val canSendDirectMms = PermissionHelper.isDefaultSmsApp(context) &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                PackageManager.PERMISSION_GRANTED &&
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

            if (canSendDirectMms && attachments.isNotEmpty()) {
                val pduAttempt = runCatching {
                    val pduFile = buildMinimalMmsPduFile(context, messageId, cleanNumbers, body, attachments)
                    val pduUri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        pduFile
                    )
                    val sentIntent = buildStatusPendingIntent(
                        context = context,
                        action = SmsStatusReceiver.ACTION_SMS_SENT,
                        messageId = messageId,
                        address = cleanNumbers.first(),
                        body = body,
                        retryCount = 1 // Do not auto-retry raw MMS PDU as SMS
                    )
                    getSmsManager(context).sendMultimediaMessage(
                        context,
                        pduUri,
                        null,
                        null,
                        sentIntent
                    )
                    "Transmitted ${channelType.protocolTag} payload directly via carrier MMS"
                }
                if (pduAttempt.isSuccess) {
                    return@runCatching pduAttempt.getOrThrow()
                }
            }

            SystemDispatchHelper.dispatchSystemMessaging(
                context = context,
                channelType = channelType,
                recipients = recipients,
                body = body,
                attachments = attachments,
                preferGoogleMessages = channelType == ChannelType.RCS
            ).getOrThrow()
        }
    }

    fun writeSentSmsToSystemProvider(context: Context, address: String, body: String) {
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, System.currentTimeMillis())
                put(Telephony.Sms.READ, 1)
                put(Telephony.Sms.SEEN, 1)
            }
            context.contentResolver.insert(Telephony.Sms.Sent.CONTENT_URI, values)
        }
    }

    fun writeIncomingSmsToSystemProvider(
        context: Context,
        address: String,
        body: String,
        timestamp: Long
    ) {
        if (!PermissionHelper.isDefaultSmsApp(context)) return
        runCatching {
            val values = ContentValues().apply {
                put(Telephony.Sms.ADDRESS, address)
                put(Telephony.Sms.BODY, body)
                put(Telephony.Sms.DATE, timestamp)
                put(Telephony.Sms.READ, 0)
                put(Telephony.Sms.SEEN, 0)
            }
            context.contentResolver.insert(Telephony.Sms.Inbox.CONTENT_URI, values)
        }
    }

    suspend fun readRecentDeviceSms(context: Context, limit: Int = 80): Result<List<DeviceSmsRecord>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(
                    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                        PackageManager.PERMISSION_GRANTED
                ) {
                    "READ_SMS permission is required to sync device SMS history."
                }
                val records = mutableListOf<DeviceSmsRecord>()
                val projection = arrayOf(
                    Telephony.Sms._ID,
                    Telephony.Sms.THREAD_ID,
                    Telephony.Sms.ADDRESS,
                    Telephony.Sms.BODY,
                    Telephony.Sms.DATE,
                    Telephony.Sms.TYPE
                )
                context.contentResolver.query(
                    Telephony.Sms.CONTENT_URI,
                    projection,
                    null,
                    null,
                    "${Telephony.Sms.DATE} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                    val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)
                    val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                    val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                    val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                    val typeIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)

                    while (cursor.moveToNext() && records.size < limit) {
                        val id = cursor.getString(idIdx).orEmpty()
                        val threadId = cursor.getLong(threadIdx)
                        val address = cursor.getString(addrIdx).orEmpty().trim()
                        val body = cursor.getString(bodyIdx).orEmpty()
                        val date = cursor.getLong(dateIdx)
                        val type = cursor.getInt(typeIdx)
                        if (address.isNotBlank() && body.isNotBlank()) {
                            val isFromMe = type == Telephony.Sms.MESSAGE_TYPE_SENT ||
                                type == Telephony.Sms.MESSAGE_TYPE_OUTBOX ||
                                type == Telephony.Sms.MESSAGE_TYPE_QUEUED
                            records.add(
                                DeviceSmsRecord(
                                    systemId = "sys-sms-$id",
                                    threadId = threadId,
                                    address = address,
                                    body = body,
                                    timestamp = date,
                                    isFromMe = isFromMe
                                )
                            )
                        }
                    }
                }
                records.reversed()
            }
        }

    fun normalizeDestinationAddress(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Preserve alphanumeric shortcodes or email-style handles verbatim
        if (trimmed.any { it.isLetter() } || trimmed.contains("@")) {
            return trimmed
        }
        val hasLeadingPlus = trimmed.startsWith("+")
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return trimmed
        return if (hasLeadingPlus) "+$digitsOnly" else digitsOnly
    }

    @SuppressLint("MissingPermission")
    private fun getSmsManager(context: Context): SmsManager {
        val subId = resolveActiveSmsSubscriptionId(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val mgr = context.getSystemService(SmsManager::class.java)
            if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                return runCatching { mgr.createForSubscriptionId(subId) }.getOrDefault(mgr)
            }
            return mgr
        }
        @Suppress("DEPRECATION")
        return if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            SmsManager.getSmsManagerForSubscriptionId(subId)
        } else {
            SmsManager.getDefault()
        }
    }

    @SuppressLint("MissingPermission")
    private fun resolveActiveSmsSubscriptionId(context: Context): Int {
        val defaultSmsSub = SubscriptionManager.getDefaultSmsSubscriptionId()
        if (defaultSmsSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return defaultSmsSub
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val firstActive = runCatching { subMgr?.activeSubscriptionInfoList?.firstOrNull()?.subscriptionId }
                .getOrNull()
            if (firstActive != null && firstActive != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                return firstActive
            }
        }
        return SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    private fun buildStatusPendingIntent(
        context: Context,
        action: String,
        messageId: String,
        address: String,
        body: String,
        retryCount: Int
    ): PendingIntent {
        val intent = Intent(context, SmsStatusReceiver::class.java).apply {
            this.action = action
            putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, messageId)
            putExtra(SmsStatusReceiver.EXTRA_RECIPIENT_ADDRESS, address)
            putExtra(SmsStatusReceiver.EXTRA_MESSAGE_BODY, body)
            putExtra(SmsStatusReceiver.EXTRA_RETRY_COUNT, retryCount)
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val reqCode = requestCodeCounter.incrementAndGet()
        return PendingIntent.getBroadcast(context, reqCode, intent, flags)
    }

    private fun buildMinimalMmsPduFile(
        context: Context,
        messageId: String,
        recipients: List<String>,
        body: String,
        attachments: List<AttachmentItem>
    ): File {
        val out = ByteArrayOutputStream()
        out.write(0x8C); out.write(0x80)
        out.write(0x98); out.write(messageId.take(24).toByteArray(Charsets.US_ASCII)); out.write(0x00)
        out.write(0x8D); out.write(0x92)
        out.write(0x89); out.write(0x01); out.write(0x81)
        recipients.forEach { addr ->
            out.write(0x97)
            out.write("$addr/TYPE=PLMN".toByteArray(Charsets.US_ASCII))
            out.write(0x00)
        }
        out.write(0x84); out.write(0xA3)

        val parts = mutableListOf<Pair<String, ByteArray>>()
        if (body.isNotBlank()) {
            parts.add("text/plain" to body.toByteArray(Charsets.UTF_8))
        }
        attachments.forEach { item ->
            val bytes = runCatching {
                context.contentResolver.openInputStream(Uri.parse(item.uriString))?.use { it.readBytes() }
            }.getOrNull()
            if (bytes != null && bytes.isNotEmpty()) {
                parts.add(item.mimeType.ifBlank { "application/octet-stream" } to bytes)
            }
        }
        writeUintVar(out, parts.size)
        parts.forEach { (mime, data) ->
            val mimeBytes = (mime + "\u0000").toByteArray(Charsets.US_ASCII)
            writeUintVar(out, mimeBytes.size)
            writeUintVar(out, data.size)
            out.write(mimeBytes)
            out.write(data)
        }

        val dir = File(context.cacheDir, "mms_pdu").apply { mkdirs() }
        return File(dir, "beam_${messageId}.pdu").apply {
            writeBytes(out.toByteArray())
        }
    }

    private fun writeUintVar(out: ByteArrayOutputStream, value: Int) {
        var v = value
        val bytes = mutableListOf<Int>()
        bytes.add(v and 0x7F)
        v = v ushr 7
        while (v > 0) {
            bytes.add((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        for (i in bytes.lastIndex downTo 0) {
            out.write(bytes[i])
        }
    }
}
