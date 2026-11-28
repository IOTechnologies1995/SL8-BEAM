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
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.model.AttachmentItem
import com.example.model.ChannelType
import com.example.model.RecipientInfo
import com.example.receiver.SmsStatusReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

data class DeviceSmsRecord(
    val systemId: String,
    val threadId: Long,
    val address: String,
    val body: String,
    val timestamp: Long,
    val isFromMe: Boolean
)

data class DeviceMmsRecord(
    val systemId: String,
    val threadId: Long,
    val address: String,
    val participantAddresses: List<String> = listOf(address),
    val body: String,
    val attachments: List<AttachmentItem>,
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

    suspend fun sendDirectMms(
        context: Context,
        messageId: String,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>,
        retryCount: Int = 0
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(
                ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
                    PackageManager.PERMISSION_GRANTED
            ) {
                "SEND_SMS permission is required to transmit carrier MMS inside BEAM."
            }
            require(context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
                "Cellular telephony hardware is unavailable for MMS."
            }
            val cleanNumbers = recipients.mapNotNull { rec ->
                normalizeDestinationAddress(rec.address).takeIf { it.isNotBlank() }
            }.distinct()
            require(cleanNumbers.isNotEmpty()) { "Add at least one valid recipient phone number." }
            require(attachments.isNotEmpty() || body.isNotBlank()) {
                "Message text or media attachment is required."
            }

            val smsManager = getSmsManager(context)
            val carrierMaxBytes = resolveCarrierMaxMmsBytes(smsManager)

            val pduUri = MmsPduBuilder.writeSendReqPduToFile(
                context = context,
                messageId = messageId,
                recipients = recipients,
                body = body,
                attachments = attachments,
                maxMmsBytes = carrierMaxBytes
            ).getOrThrow()

            grantMmsServiceReadPermission(context, pduUri)

            val sentIntent = buildStatusPendingIntent(
                context = context,
                action = SmsStatusReceiver.ACTION_MMS_SENT,
                messageId = messageId,
                address = cleanNumbers.joinToString(","),
                body = body,
                retryCount = retryCount
            )
            smsManager.sendMultimediaMessage(
                context,
                pduUri,
                null,
                null,
                sentIntent
            )
            when {
                cleanNumbers.size > 1 && attachments.isNotEmpty() ->
                    "Transmitted Group MMS (${attachments.size} media) to ${cleanNumbers.size} recipients"
                cleanNumbers.size > 1 ->
                    "Transmitted Group MMS to ${cleanNumbers.size} recipients"
                attachments.any { it.isVideo } ->
                    "Transmitted video MMS directly via carrier"
                attachments.any { it.isImage } ->
                    "Transmitted photo MMS directly via carrier"
                else ->
                    "Transmitted MMS directly via carrier radio"
            }
        }
    }

    /**
     * Re-submits an already generated MMS PDU file on transient MMS_ERROR_RETRY without re-encoding.
     */
    suspend fun retrySendMmsPduFile(
        context: Context,
        messageId: String,
        address: String,
        body: String,
        retryCount: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val pduFile = File(File(context.filesDir, "mms_out"), "send_$messageId.pdu")
            require(pduFile.exists() && pduFile.length() > 0L) {
                "Saved MMS PDU is no longer available for retry."
            }
            val pduUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pduFile)
            grantMmsServiceReadPermission(context, pduUri)
            val sentIntent = buildStatusPendingIntent(
                context = context,
                action = SmsStatusReceiver.ACTION_MMS_SENT,
                messageId = messageId,
                address = address,
                body = body,
                retryCount = retryCount
            )
            getSmsManager(context).sendMultimediaMessage(context, pduUri, null, null, sentIntent)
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
        val cleanCount = recipients.mapNotNull { normalizeDestinationAddress(it.address).takeIf { n -> n.isNotBlank() } }
            .distinct().size
        // True Group Messaging on SMS/MMS/RCS requires Group MMS (single PDU with multiple To headers)
        if (attachments.isEmpty() && cleanCount <= 1) {
            sendDirectSms(context, messageId, recipients, body)
        } else {
            sendDirectMms(context, messageId, recipients, body, attachments)
        }
    }

    private fun grantMmsServiceReadPermission(context: Context, pduUri: Uri) {
        val mmsPackages = listOf(
            "com.android.mms.service",
            "com.android.phone",
            "com.sec.mms",
            "com.samsung.android.messaging"
        )
        mmsPackages.forEach { pkg ->
            runCatching {
                context.grantUriPermission(
                    pkg,
                    pduUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    private fun resolveCarrierMaxMmsBytes(smsManager: SmsManager): Int {
        val reported = runCatching {
            smsManager.carrierConfigValues?.getInt(SmsManager.MMS_CONFIG_MAX_MESSAGE_SIZE, 0) ?: 0
        }.getOrDefault(0)
        return if (reported in 100_000..2_000_000) {
            reported
        } else {
            MmsPduBuilder.DEFAULT_CARRIER_MAX_MMS_BYTES
        }
    }

    @SuppressLint("MissingPermission", "HardwareIds")
    fun getOwnPhoneNumberKey(context: Context): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        return runCatching {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subId = resolveActiveSmsSubscriptionId(context)
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID
            ) {
                subMgr?.getPhoneNumber(subId)
            } else {
                @Suppress("DEPRECATION")
                subMgr?.activeSubscriptionInfoList?.firstOrNull()?.number
            }
            raw?.takeIf { it.isNotBlank() }?.let {
                com.example.data.local.ContactDirectoryHelper.normalizePhoneKey(it)
            }?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    suspend fun downloadIncomingMms(
        context: Context,
        messageId: String,
        conversationId: String,
        senderAddress: String,
        senderName: String,
        contentLocation: String,
        transactionId: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(contentLocation.isNotBlank()) {
                "MMS notification did not include a carrier download URL."
            }
            require(context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) {
                "Cellular telephony hardware is unavailable for MMS download."
            }

            val inDir = File(context.filesDir, "mms_in").apply { mkdirs() }
            val pduFile = File(inDir, "download_$messageId.pdu")
            if (!pduFile.exists()) {
                pduFile.createNewFile()
            } else {
                FileOutputStream(pduFile, false).use { /* truncate previous attempt */ }
            }

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pduFile
            )
            // Best-effort explicit grant to system MMS service package in addition to SmsManager grant
            runCatching {
                context.grantUriPermission(
                    "com.android.mms.service",
                    contentUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }

            val intent = Intent(context, SmsStatusReceiver::class.java).apply {
                action = SmsStatusReceiver.ACTION_MMS_DOWNLOADED
                putExtra(SmsStatusReceiver.EXTRA_MESSAGE_ID, messageId)
                putExtra(SmsStatusReceiver.EXTRA_CONVERSATION_ID, conversationId)
                putExtra(SmsStatusReceiver.EXTRA_RECIPIENT_ADDRESS, senderAddress)
                putExtra(SmsStatusReceiver.EXTRA_SENDER_NAME, senderName)
                putExtra(SmsStatusReceiver.EXTRA_MMS_CONTENT_LOCATION, contentLocation)
                putExtra(SmsStatusReceiver.EXTRA_MMS_TRANSACTION_ID, transactionId)
            }
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val downloadedIntent = PendingIntent.getBroadcast(
                context,
                requestCodeCounter.incrementAndGet(),
                intent,
                flags
            )

            getSmsManager(context).downloadMultimediaMessage(
                context,
                contentLocation,
                contentUri,
                null,
                downloadedIntent
            )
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

    suspend fun readRecentDeviceMms(
        context: Context,
        limit: Int = 25,
        isAlreadyImported: suspend (String) -> Boolean = { false }
    ): Result<List<DeviceMmsRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            require(
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
                    PackageManager.PERMISSION_GRANTED
            ) {
                "READ_SMS permission is required to sync device MMS media."
            }
            val records = mutableListOf<DeviceMmsRecord>()
            val projection = arrayOf(
                Telephony.Mms._ID,
                Telephony.Mms.THREAD_ID,
                Telephony.Mms.DATE,
                Telephony.Mms.MESSAGE_BOX
            )
            context.contentResolver.query(
                Telephony.Mms.CONTENT_URI,
                projection,
                null,
                null,
                "${Telephony.Mms.DATE} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(Telephony.Mms._ID)
                val threadIdx = cursor.getColumnIndex(Telephony.Mms.THREAD_ID)
                val dateIdx = cursor.getColumnIndex(Telephony.Mms.DATE)
                val boxIdx = cursor.getColumnIndex(Telephony.Mms.MESSAGE_BOX)

                while (cursor.moveToNext() && records.size < limit) {
                    val mmsId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    if (mmsId.isBlank()) continue
                    val systemId = "sys-mms-$mmsId"
                    if (isAlreadyImported(systemId)) continue

                    val threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else 0L
                    val rawDate = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                    val timestamp = if (rawDate in 1L..9_999_999_999L) rawDate * 1000L else rawDate
                    val msgBox = if (boxIdx >= 0) cursor.getInt(boxIdx) else Telephony.Mms.MESSAGE_BOX_INBOX
                    val isFromMe = msgBox == Telephony.Mms.MESSAGE_BOX_SENT ||
                        msgBox == Telephony.Mms.MESSAGE_BOX_OUTBOX

                    val (senderAddr, allPeers) = readMmsParticipants(context, mmsId, isFromMe)
                    val primaryAddr = senderAddr ?: allPeers.firstOrNull().orEmpty()
                    if (primaryAddr.isBlank()) continue

                    val (textBody, attachments) = readMmsParts(context, mmsId)
                    if (textBody.isBlank() && attachments.isEmpty()) continue

                    records.add(
                        DeviceMmsRecord(
                            systemId = systemId,
                            threadId = threadId,
                            address = primaryAddr,
                            participantAddresses = allPeers.ifEmpty { listOf(primaryAddr) },
                            body = textBody,
                            attachments = attachments,
                            timestamp = if (timestamp > 0L) timestamp else System.currentTimeMillis(),
                            isFromMe = isFromMe
                        )
                    )
                }
            }
            records.reversed()
        }
    }

    private fun readMmsParticipants(
        context: Context,
        mmsId: String,
        isFromMe: Boolean
    ): Pair<String?, List<String>> {
        val ownKey = getOwnPhoneNumberKey(context)
        var fromAddr: String? = null
        val allPeers = mutableListOf<String>()
        val seenKeys = mutableSetOf<String>()
        runCatching {
            // PduHeaders.FROM = 0x89 (137), TO = 0x97 (151), CC = 0x82 (130)
            val uri = Uri.parse("content://mms/$mmsId/addr")
            context.contentResolver.query(
                uri,
                arrayOf("address", "type"),
                null,
                null,
                null
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndex("address")
                val typeIdx = cursor.getColumnIndex("type")
                while (cursor.moveToNext()) {
                    val addr = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty().trim() else ""
                    val type = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
                    if (addr.isBlank() || addr.equals("insert-address-token", ignoreCase = true)) continue
                    val key = com.example.data.local.ContactDirectoryHelper.normalizePhoneKey(addr)
                    if (type == 137 && fromAddr == null) {
                        fromAddr = addr
                    }
                    if (!ownKey.isNullOrBlank() && key == ownKey) continue
                    if (type == 137 || type == 151 || type == 130) {
                        if (key.isNotBlank() && seenKeys.add(key)) {
                            allPeers.add(addr)
                        }
                    }
                }
            }
        }
        val primary = if (isFromMe) allPeers.firstOrNull() ?: fromAddr else fromAddr ?: allPeers.firstOrNull()
        return primary to allPeers
    }

    private fun readMmsParts(context: Context, mmsId: String): Pair<String, List<AttachmentItem>> {
        val textParts = mutableListOf<String>()
        val attachments = mutableListOf<AttachmentItem>()
        runCatching {
            val partUri = Uri.parse("content://mms/part")
            context.contentResolver.query(
                partUri,
                arrayOf("_id", "ct", "name", "cl", "text"),
                "mid = ?",
                arrayOf(mmsId),
                null
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex("_id")
                val ctIdx = cursor.getColumnIndex("ct")
                val nameIdx = cursor.getColumnIndex("name")
                val clIdx = cursor.getColumnIndex("cl")
                val textIdx = cursor.getColumnIndex("text")
                while (cursor.moveToNext()) {
                    val partId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else continue
                    val ct = if (ctIdx >= 0) cursor.getString(ctIdx).orEmpty().lowercase() else ""
                    val rawName = (if (nameIdx >= 0) cursor.getString(nameIdx) else null)
                        ?: (if (clIdx >= 0) cursor.getString(clIdx) else null)
                        ?: "mms_$partId"
                    when {
                        ct == "text/plain" -> {
                            val inlineText = if (textIdx >= 0) cursor.getString(textIdx).orEmpty() else ""
                            val resolvedText = inlineText.ifBlank {
                                runCatching {
                                    context.contentResolver.openInputStream(Uri.parse("content://mms/part/$partId"))
                                        ?.bufferedReader()
                                        ?.use { it.readText() }
                                }.getOrNull().orEmpty()
                            }.trim()
                            if (resolvedText.isNotBlank()) textParts.add(resolvedText)
                        }
                        ct.startsWith("image/") || ct.startsWith("video/") || ct.startsWith("audio/") -> {
                            val cached = cacheMmsPartToAppStorage(context, mmsId, partId, rawName, ct)
                            if (cached != null) attachments.add(cached)
                        }
                    }
                }
            }
        }
        return textParts.joinToString("\n") to attachments
    }

    private fun cacheMmsPartToAppStorage(
        context: Context,
        mmsId: String,
        partId: String,
        rawName: String,
        mimeType: String
    ): AttachmentItem? = runCatching {
        val dir = File(context.filesDir, "beam_attachments").apply { mkdirs() }
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.let { ".$it" } ?: ""
        val sanitized = rawName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "mms_$partId" }
        val fileName = if (sanitized.contains('.')) sanitized else "$sanitized$ext"
        val destFile = File(dir, "mms_${mmsId}_${partId}_$fileName")
        if (!destFile.exists() || destFile.length() == 0L) {
            val partContentUri = Uri.parse("content://mms/part/$partId")
            val copied = context.contentResolver.openInputStream(partContentUri)?.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            } ?: 0L
            if (copied <= 0L) {
                runCatching { destFile.delete() }
                return null
            }
        }
        val providerUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        AttachmentItem(
            uriString = providerUri.toString(),
            displayName = rawName,
            mimeType = mimeType,
            sizeBytes = destFile.length()
        )
    }.getOrNull()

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
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val activeSubs = runCatching { subMgr?.activeSubscriptionInfoList }.getOrNull().orEmpty()
            if (defaultSmsSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID &&
                activeSubs.any { it.subscriptionId == defaultSmsSub }
            ) {
                return defaultSmsSub
            }
            val firstActive = activeSubs.firstOrNull()?.subscriptionId
            if (firstActive != null && firstActive != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                return firstActive
            }
        }
        if (defaultSmsSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            return defaultSmsSub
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
}
