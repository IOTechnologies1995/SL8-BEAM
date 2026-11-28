package com.example.data.dispatch

import android.content.Context
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.model.AttachmentItem
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

data class MmsNotificationInd(
    val messageType: Int,
    val transactionId: String,
    val contentLocation: String,
    val fromAddress: String?,
    val subject: String,
    val messageSize: Long
)

data class ParsedMmsRetrieve(
    val fromAddress: String?,
    val toAddresses: List<String> = emptyList(),
    val ccAddresses: List<String> = emptyList(),
    val subject: String,
    val textBody: String,
    val attachments: List<AttachmentItem>,
    val rawPartCount: Int
) {
    /**
     * Returns all distinct peer addresses (From + To + Cc) excluding the user's own number.
     * When size > 1, this MMS belongs to a Group MMS thread.
     */
    fun distinctPeerAddresses(ownPhoneKey: String?, normalizeKey: (String) -> String): List<String> {
        val seenKeys = mutableSetOf<String>()
        val result = mutableListOf<String>()
        val candidates = buildList {
            fromAddress?.takeIf { it.isNotBlank() }?.let { add(it) }
            addAll(toAddresses)
            addAll(ccAddresses)
        }
        candidates.forEach { raw ->
            val cleaned = raw.trim()
            if (cleaned.isBlank() || cleaned.equals("insert-address-token", ignoreCase = true)) return@forEach
            val key = normalizeKey(cleaned)
            if (key.isBlank()) return@forEach
            if (!ownPhoneKey.isNullOrBlank() && key == ownPhoneKey) return@forEach
            if (seenKeys.add(key)) {
                result.add(cleaned)
            }
        }
        return result
    }
}

/**
 * Spec-compliant OMA MMS (WAP-209) binary PDU parser for incoming M-Notification.ind
 * WAP pushes and downloaded M-Retrieve.conf multimedia payloads (photos, videos, audio, text).
 */
object MmsPduParser {

    const val MESSAGE_TYPE_SEND_REQ = 0x80
    const val MESSAGE_TYPE_NOTIFICATION_IND = 0x82
    const val MESSAGE_TYPE_RETRIEVE_CONF = 0x84

    // OMA-TS-WSP Well-Known Content-Type assignments (Table 40)
    private val WELL_KNOWN_CONTENT_TYPES = mapOf(
        0x00 to "*/*",
        0x01 to "text/*",
        0x02 to "text/html",
        0x03 to "text/plain",
        0x04 to "text/x-hdml",
        0x05 to "text/x-ttml",
        0x06 to "text/x-vCalendar",
        0x07 to "text/x-vCard",
        0x08 to "text/vnd.wap.wml",
        0x09 to "text/vnd.wap.wmlscript",
        0x0A to "text/vnd.wap.wta-event",
        0x0B to "multipart/*",
        0x0C to "multipart/mixed",
        0x0D to "multipart/form-data",
        0x0E to "multipart/byteranges",
        0x0F to "multipart/alternative",
        0x10 to "application/*",
        0x11 to "application/java-vm",
        0x12 to "application/x-www-form-urlencoded",
        0x13 to "application/x-hdmlc",
        0x14 to "application/vnd.wap.wmlc",
        0x15 to "application/vnd.wap.wmlscriptc",
        0x16 to "application/vnd.wap.wta-eventc",
        0x17 to "application/vnd.wap.uaprof",
        0x18 to "application/vnd.wap.wtls-ca-certificate",
        0x19 to "application/vnd.wap.wtls-user-certificate",
        0x1A to "application/x-x509-ca-cert",
        0x1B to "application/x-x509-user-cert",
        0x1C to "image/*",
        0x1D to "image/gif",
        0x1E to "image/jpeg",
        0x1F to "image/tiff",
        0x20 to "image/vnd.wap.wbmp",
        0x21 to "image/png",
        0x22 to "application/vnd.wap.multipart.*",
        0x23 to "application/vnd.wap.multipart.mixed",
        0x24 to "application/vnd.wap.multipart.form-data",
        0x25 to "application/vnd.wap.multipart.byteranges",
        0x26 to "application/vnd.wap.multipart.alternative",
        0x27 to "application/xml",
        0x28 to "text/xml",
        0x29 to "application/vnd.wap.wbxml",
        0x2A to "application/x-x968-cross-cert",
        0x2B to "application/x-x968-ca-cert",
        0x2C to "application/x-x968-user-cert",
        0x2D to "text/vnd.wap.si",
        0x2E to "application/vnd.wap.sic",
        0x2F to "text/vnd.wap.sl",
        0x30 to "application/vnd.wap.slc",
        0x31 to "text/vnd.wap.co",
        0x32 to "application/vnd.wap.coc",
        0x33 to "application/vnd.wap.multipart.related",
        0x34 to "application/vnd.wap.sia",
        0x35 to "text/vnd.wap.connectivity-xml",
        0x36 to "application/vnd.wap.connectivity-wbxml",
        0x3E to "application/smil"
    )

    fun parseNotificationInd(pdu: ByteArray?): MmsNotificationInd {
        if (pdu == null || pdu.isEmpty()) {
            return MmsNotificationInd(0, "", "", null, "", 0L)
        }
        val reader = PduReader(pdu)
        var messageType = 0
        var transactionId = ""
        var contentLocation = ""
        var fromAddress: String? = null
        var subject = ""
        var messageSize = 0L

        runCatching {
            while (reader.hasRemaining()) {
                val field = reader.readUnsignedByte()
                if (field < 0x80) {
                    // Application-header: Token-text \0 + Text-string \0
                    reader.unread()
                    reader.readTextString()
                    reader.readTextString()
                    continue
                }
                when (field) {
                    0x8C -> messageType = reader.readUnsignedByte() // X-Mms-Message-Type
                    0x98 -> transactionId = reader.readTextString() // X-Mms-Transaction-Id
                    0x8D -> reader.readUnsignedByte() // X-Mms-MMS-Version
                    0x83 -> contentLocation = reader.readTextString() // X-Mms-Content-Location
                    0x89 -> fromAddress = parseFromHeader(reader) // From
                    0x96 -> subject = reader.readEncodedStringValue() // Subject
                    0x8E -> messageSize = reader.readLongInteger() // X-Mms-Message-Size
                    0x8A -> { // X-Mms-Message-Class
                        val next = reader.peekUnsignedByte()
                        if (next >= 0x80) reader.readUnsignedByte() else reader.readTextString()
                    }
                    0x88 -> reader.skipValueLengthPayload() // X-Mms-Expiry
                    0x85 -> reader.readLongInteger() // Date
                    0x8B -> reader.readTextString() // Message-Id
                    0x84 -> break // Content-Type ends headers
                    else -> skipGenericMmsHeaderValue(reader, field)
                }
            }
        }

        val fallbackFrom = fromAddress?.takeIf { it.isNotBlank() } ?: extractPlmnAddressFallback(pdu)
        val fallbackLocation = contentLocation.trim().ifBlank { extractUrlFallback(pdu).orEmpty() }

        return MmsNotificationInd(
            messageType = messageType,
            transactionId = transactionId.trim(),
            contentLocation = fallbackLocation,
            fromAddress = fallbackFrom?.let { stripPlmnSuffix(it) },
            subject = subject.trim(),
            messageSize = messageSize
        )
    }

    fun parseRetrieveConfAndSaveMedia(
        context: Context,
        messageId: String,
        pdu: ByteArray
    ): ParsedMmsRetrieve {
        val reader = PduReader(pdu)
        var fromAddress: String? = null
        val toAddresses = mutableListOf<String>()
        val ccAddresses = mutableListOf<String>()
        var subject = ""
        var topContentType = "application/vnd.wap.multipart.mixed"

        // 1. Parse MMS top-level headers up to Content-Type (0x84)
        while (reader.hasRemaining()) {
            val field = reader.readUnsignedByte()
            if (field < 0x80) {
                reader.unread()
                reader.readTextString()
                reader.readTextString()
                continue
            }
            when (field) {
                0x8C -> reader.readUnsignedByte() // X-Mms-Message-Type
                0x98 -> reader.readTextString() // X-Mms-Transaction-Id
                0x8D -> reader.readUnsignedByte() // X-Mms-MMS-Version
                0x8B -> reader.readTextString() // Message-Id
                0x85 -> reader.readLongInteger() // Date
                0x89 -> fromAddress = parseFromHeader(reader) // From
                0x97 -> { // To
                    val addr = stripPlmnSuffix(reader.readEncodedStringValue())
                    if (addr.isNotBlank() && !addr.equals("insert-address-token", ignoreCase = true)) {
                        toAddresses.add(addr)
                    }
                }
                0x82 -> { // Cc
                    val addr = stripPlmnSuffix(reader.readEncodedStringValue())
                    if (addr.isNotBlank() && !addr.equals("insert-address-token", ignoreCase = true)) {
                        ccAddresses.add(addr)
                    }
                }
                0x81 -> reader.readEncodedStringValue() // Bcc
                0x96 -> subject = reader.readEncodedStringValue() // Subject
                0x8A -> { // X-Mms-Message-Class
                    val next = reader.peekUnsignedByte()
                    if (next >= 0x80) reader.readUnsignedByte() else reader.readTextString()
                }
                0x8E -> reader.readLongInteger() // X-Mms-Message-Size
                0x88 -> reader.skipValueLengthPayload() // X-Mms-Expiry
                0x94 -> reader.readEncodedStringValue() // X-Mms-Retrieve-Text
                0x84 -> { // Content-Type (ALWAYS last header before body)
                    topContentType = readContentTypeValue(reader).mimeType
                    break
                }
                else -> skipGenericMmsHeaderValue(reader, field)
            }
        }

        val cleanFrom = (fromAddress?.takeIf { it.isNotBlank() } ?: extractPlmnAddressFallback(pdu))
            ?.let { stripPlmnSuffix(it) }

        val textParts = mutableListOf<String>()
        val attachments = mutableListOf<AttachmentItem>()
        var rawPartCount = 0

        if (!reader.hasRemaining()) {
            return ParsedMmsRetrieve(
                fromAddress = cleanFrom,
                toAddresses = toAddresses.distinct(),
                ccAddresses = ccAddresses.distinct(),
                subject = subject.trim(),
                textBody = "",
                attachments = emptyList(),
                rawPartCount = 0
            )
        }

        val isMultipart = topContentType.contains("multipart", ignoreCase = true)
        if (!isMultipart) {
            val remaining = reader.readRemainingBytes()
            if (remaining.isNotEmpty()) {
                rawPartCount = 1
                handlePart(
                    context = context,
                    messageId = messageId,
                    index = 0,
                    mimeType = topContentType,
                    fileName = "mms_payload",
                    charsetName = "UTF-8",
                    data = remaining,
                    textParts = textParts,
                    attachments = attachments
                )
            }
        } else {
            // 2. Parse WSP Multipart Body: nEntries (uintvar) followed by parts
            val nEntries = reader.readUintvar().coerceIn(0, 64)
            rawPartCount = nEntries
            for (index in 0 until nEntries) {
                if (!reader.hasRemaining()) break
                val headersLen = reader.readUintvar()
                val dataLen = reader.readUintvar()
                if (headersLen < 0 || dataLen < 0) break

                val headerBytes = reader.readExactBytes(headersLen)
                val dataBytes = reader.readExactBytes(dataLen)
                if (dataBytes.isEmpty()) continue

                val partMeta = parsePartHeaders(headerBytes)
                handlePart(
                    context = context,
                    messageId = messageId,
                    index = index,
                    mimeType = partMeta.mimeType,
                    fileName = partMeta.fileName ?: "mms_media_$index",
                    charsetName = partMeta.charsetName,
                    data = dataBytes,
                    textParts = textParts,
                    attachments = attachments
                )
            }
        }

        return ParsedMmsRetrieve(
            fromAddress = cleanFrom,
            toAddresses = toAddresses.distinct(),
            ccAddresses = ccAddresses.distinct(),
            subject = subject.trim(),
            textBody = textParts.joinToString("\n").trim(),
            attachments = attachments,
            rawPartCount = rawPartCount
        )
    }

    private fun handlePart(
        context: Context,
        messageId: String,
        index: Int,
        mimeType: String,
        fileName: String,
        charsetName: String,
        data: ByteArray,
        textParts: MutableList<String>,
        attachments: MutableList<AttachmentItem>
    ) {
        val lowerMime = mimeType.lowercase().substringBefore(';').trim()
        // Ignore SMIL layout metadata XML so users only see actual text/photos/videos
        if (lowerMime.contains("smil") || fileName.endsWith(".smil", ignoreCase = true)) {
            return
        }
        if (lowerMime == "text/plain") {
            val charset = runCatching { Charset.forName(charsetName) }.getOrDefault(StandardCharsets.UTF_8)
            val decoded = String(data, charset).trim()
            if (decoded.isNotBlank()) {
                textParts.add(decoded)
            }
            return
        }

        val sniffedMime = sniffMimeType(lowerMime, fileName, data)
        if (sniffedMime == "text/plain") {
            val decoded = String(data, StandardCharsets.UTF_8).trim()
            if (decoded.isNotBlank()) textParts.add(decoded)
            return
        }

        val saved = saveMediaPartToAppStorage(context, messageId, index, fileName, sniffedMime, data)
        if (saved != null) {
            attachments.add(saved)
        }
    }

    private fun saveMediaPartToAppStorage(
        context: Context,
        messageId: String,
        index: Int,
        rawName: String,
        mimeType: String,
        data: ByteArray
    ): AttachmentItem? = runCatching {
        val dir = File(context.filesDir, "beam_attachments").apply { mkdirs() }
        val sanitizedBase = rawName
            .substringAfterLast('/')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .take(56)
            .ifBlank {
                when {
                    mimeType.startsWith("image/") -> "photo_$index"
                    mimeType.startsWith("video/") -> "video_$index"
                    mimeType.startsWith("audio/") -> "audio_$index"
                    else -> "mms_part_$index"
                }
            }
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: when (mimeType) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/gif" -> "gif"
                "image/webp" -> "webp"
                "image/heic" -> "heic"
                "video/mp4" -> "mp4"
                "video/3gpp" -> "3gp"
                "video/quicktime" -> "mov"
                else -> null
            }
        val finalName = if (sanitizedBase.contains('.')) {
            sanitizedBase
        } else if (!ext.isNullOrBlank()) {
            "$sanitizedBase.$ext"
        } else {
            sanitizedBase
        }
        val destFile = File(dir, "mms_in_${messageId}_${index}_$finalName")
        FileOutputStream(destFile).use { it.write(data) }
        val providerUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            destFile
        )
        AttachmentItem(
            uriString = providerUri.toString(),
            displayName = finalName,
            mimeType = mimeType,
            sizeBytes = destFile.length()
        )
    }.getOrNull()

    private fun sniffMimeType(declaredMime: String, fileName: String, data: ByteArray): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val extMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)

        // Magic byte sniffing for common MMS photo & video formats
        val magicMime = when {
            data.size >= 3 &&
                (data[0].toInt() and 0xFF) == 0xFF &&
                (data[1].toInt() and 0xFF) == 0xD8 &&
                (data[2].toInt() and 0xFF) == 0xFF -> "image/jpeg"

            data.size >= 8 &&
                (data[0].toInt() and 0xFF) == 0x89 &&
                data[1].toInt() == 0x50 &&
                data[2].toInt() == 0x4E &&
                data[3].toInt() == 0x47 -> "image/png"

            data.size >= 6 &&
                String(data, 0, 4, StandardCharsets.US_ASCII) == "GIF8" -> "image/gif"

            data.size >= 12 &&
                String(data, 0, 4, StandardCharsets.US_ASCII) == "RIFF" &&
                String(data, 8, 4, StandardCharsets.US_ASCII) == "WEBP" -> "image/webp"

            data.size >= 12 &&
                String(data, 4, 4, StandardCharsets.US_ASCII) == "ftyp" -> {
                val brand = String(data, 8, 4, StandardCharsets.US_ASCII).lowercase()
                when {
                    brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("mif1") -> "image/heic"
                    brand.startsWith("3gp") || brand.startsWith("3g2") -> "video/3gpp"
                    brand.startsWith("qt") -> "video/quicktime"
                    else -> "video/mp4"
                }
            }

            else -> null
        }

        return when {
            declaredMime.isNotBlank() &&
                declaredMime != "*/*" &&
                declaredMime != "application/octet-stream" &&
                !declaredMime.endsWith("/*") -> declaredMime
            magicMime != null -> magicMime
            !extMime.isNullOrBlank() -> extMime
            declaredMime.isNotBlank() -> declaredMime
            else -> "application/octet-stream"
        }
    }

    private data class ContentTypeResult(
        val mimeType: String,
        val charsetName: String = "UTF-8",
        val nameParam: String? = null
    )

    private data class PartMeta(
        val mimeType: String,
        val fileName: String?,
        val charsetName: String
    )

    private fun parsePartHeaders(headerBytes: ByteArray): PartMeta {
        if (headerBytes.isEmpty()) {
            return PartMeta("application/octet-stream", null, "UTF-8")
        }
        val reader = PduReader(headerBytes)
        val ct = readContentTypeValue(reader)
        var contentLocation: String? = null
        var contentId: String? = null

        runCatching {
            while (reader.hasRemaining()) {
                val h = reader.readUnsignedByte()
                when (h) {
                    0x8E -> contentLocation = reader.readTextString() // Content-Location
                    0xC0 -> contentId = reader.readQuotedOrTextString() // Content-ID
                    0xAE -> { // Content-Disposition
                        val first = reader.peekUnsignedByte()
                        if (first >= 0x80) {
                            reader.readUnsignedByte()
                        } else if (first <= 31) {
                            reader.skipValueLengthPayload()
                        } else {
                            reader.readTextString()
                        }
                    }
                    else -> {
                        if (h < 0x80) {
                            reader.unread()
                            val hdrName = reader.readTextString().lowercase()
                            val hdrVal = reader.readTextString()
                            if (hdrName == "content-location" && contentLocation.isNullOrBlank()) {
                                contentLocation = hdrVal
                            }
                        } else {
                            val next = reader.peekUnsignedByte()
                            if (next < 0) break
                            when {
                                next >= 0x80 -> reader.readUnsignedByte()
                                next <= 31 -> reader.skipValueLengthPayload()
                                else -> reader.readTextString()
                            }
                        }
                    }
                }
            }
        }

        val resolvedName = contentLocation?.trim()?.takeIf { it.isNotBlank() }
            ?: ct.nameParam?.trim()?.takeIf { it.isNotBlank() }
            ?: contentId?.trim()?.trim('<', '>')?.takeIf { it.isNotBlank() }

        return PartMeta(
            mimeType = ct.mimeType,
            fileName = resolvedName,
            charsetName = ct.charsetName
        )
    }

    private fun readContentTypeValue(reader: PduReader): ContentTypeResult {
        if (!reader.hasRemaining()) return ContentTypeResult("application/octet-stream")
        val first = reader.peekUnsignedByte()
        if (first >= 0x80) {
            val code = reader.readUnsignedByte() and 0x7F
            return ContentTypeResult(WELL_KNOWN_CONTENT_TYPES[code] ?: "application/octet-stream")
        }
        if (first <= 31) {
            // Content-general-form: Value-length Media-type Parameter*
            val len = reader.readValueLength()
            val subBytes = reader.readExactBytes(len)
            val sub = PduReader(subBytes)
            val mediaFirst = sub.peekUnsignedByte()
            val mime = when {
                mediaFirst < 0 -> "application/octet-stream"
                mediaFirst >= 0x80 -> {
                    val code = sub.readUnsignedByte() and 0x7F
                    WELL_KNOWN_CONTENT_TYPES[code] ?: "application/octet-stream"
                }
                else -> sub.readTextString()
            }
            var charsetName = "UTF-8"
            var nameParam: String? = null
            runCatching {
                while (sub.hasRemaining()) {
                    val p = sub.readUnsignedByte()
                    when (p) {
                        0x81 -> { // Charset parameter
                            val mib = sub.readIntegerValue()
                            charsetName = mibEnumToCharset(mib)
                        }
                        0x85, 0x97 -> { // Name / Filename parameter
                            nameParam = sub.readTextString()
                        }
                        0x89, 0x8A, 0x8B -> { // Type / Start / Start-info
                            val next = sub.peekUnsignedByte()
                            if (next >= 0x80) sub.readUnsignedByte() else sub.readTextString()
                        }
                        else -> {
                            if (p < 0x80) {
                                sub.unread()
                                val key = sub.readTextString().lowercase()
                                val value = sub.readTextString()
                                if (key == "name" || key == "filename") nameParam = value
                            } else {
                                val next = sub.peekUnsignedByte()
                                if (next < 0) break
                                if (next >= 0x80) sub.readUnsignedByte()
                                else if (next <= 31) sub.skipValueLengthPayload()
                                else sub.readTextString()
                            }
                        }
                    }
                }
            }
            return ContentTypeResult(mime, charsetName, nameParam)
        }
        return ContentTypeResult(reader.readTextString())
    }

    private fun parseFromHeader(reader: PduReader): String? {
        val len = reader.readValueLength()
        if (len <= 0) return null
        val subBytes = reader.readExactBytes(len)
        val sub = PduReader(subBytes)
        if (!sub.hasRemaining()) return null
        val token = sub.readUnsignedByte()
        return if (token == 0x80) { // Address-present-token
            sub.readEncodedStringValue().takeIf { it.isNotBlank() }
        } else {
            null // 0x81 Insert-address-token
        }
    }

    private fun skipGenericMmsHeaderValue(reader: PduReader, headerField: Int) {
        if (!reader.hasRemaining()) return
        // Single-byte well-known boolean/enum MMS headers
        when (headerField) {
            0x86, // X-Mms-Delivery-Report
            0x87, // X-Mms-Delivery-Time (actually value-length, handled below)
            0x8F, // X-Mms-Priority
            0x90, // X-Mms-Read-Report
            0x91, // X-Mms-Report-Allowed
            0x92, // X-Mms-Response-Status
            0x95, // X-Mms-Retrieve-Status
            0x99, // X-Mms-Status
            0x9A, // X-Mms-Reply-Charging
            0x9B, // X-Mms-Reply-Charging-Deadline
            0x9D, // X-Mms-Reply-Charging-Size
            0xA2, // X-Mms-Distribution-Indicator
            0xA7, // X-Mms-Store
            0xA9, // X-Mms-Stored
            0xAB, // X-Mms-Content-Class
            0xAC, // X-Mms-DRM-Content
            0xAD -> { // X-Mms-Adaptation-Allowed
                if (headerField == 0x87 || headerField == 0x9B) {
                    reader.skipValueLengthPayload()
                } else {
                    val peek = reader.peekUnsignedByte()
                    if (peek >= 0x80) reader.readUnsignedByte()
                    else if (peek <= 31) reader.skipValueLengthPayload()
                    else reader.readTextString()
                }
                return
            }
        }
        val next = reader.peekUnsignedByte()
        when {
            next < 0 -> Unit
            next >= 0x80 -> reader.readUnsignedByte()
            next <= 31 -> reader.skipValueLengthPayload()
            else -> reader.readTextString()
        }
    }

    private fun mibEnumToCharset(mib: Int): String = when (mib) {
        3 -> "US-ASCII"
        4 -> "ISO-8859-1"
        106 -> "UTF-8"
        1015 -> "UTF-16"
        else -> "UTF-8"
    }

    private fun stripPlmnSuffix(raw: String): String =
        raw.substringBefore("/TYPE=").trim()

    private fun extractPlmnAddressFallback(pdu: ByteArray): String? {
        val text = String(pdu, StandardCharsets.ISO_8859_1)
        val match = Regex("(\\+?\\d{7,15})/TYPE=PLMN").find(text)
        return match?.groupValues?.getOrNull(1)
    }

    private fun extractUrlFallback(pdu: ByteArray): String? {
        val text = String(pdu, StandardCharsets.ISO_8859_1)
        val match = Regex("https?://[\\x21-\\x7E]+").find(text)
        return match?.value?.trim()
    }

    private class PduReader(private val data: ByteArray) {
        private var pos = 0

        fun hasRemaining(): Boolean = pos < data.size

        fun unread() {
            if (pos > 0) pos--
        }

        fun peekUnsignedByte(): Int =
            if (pos < data.size) data[pos].toInt() and 0xFF else -1

        fun readUnsignedByte(): Int {
            if (pos >= data.size) return -1
            return data[pos++].toInt() and 0xFF
        }

        fun readExactBytes(count: Int): ByteArray {
            if (count <= 0 || pos >= data.size) return ByteArray(0)
            val available = (data.size - pos).coerceAtMost(count)
            val out = data.copyOfRange(pos, pos + available)
            pos += available
            return out
        }

        fun readRemainingBytes(): ByteArray {
            if (pos >= data.size) return ByteArray(0)
            val out = data.copyOfRange(pos, data.size)
            pos = data.size
            return out
        }

        fun readUintvar(): Int {
            var value = 0
            var count = 0
            while (hasRemaining() && count < 5) {
                val b = readUnsignedByte()
                value = (value shl 7) or (b and 0x7F)
                count++
                if ((b and 0x80) == 0) break
            }
            return value
        }

        fun readValueLength(): Int {
            if (!hasRemaining()) return 0
            val first = readUnsignedByte()
            return when {
                first < 31 -> first
                first == 31 -> readUintvar()
                else -> 0
            }
        }

        fun skipValueLengthPayload() {
            val len = readValueLength()
            if (len > 0) {
                pos = (pos + len).coerceAtMost(data.size)
            }
        }

        fun readLongInteger(): Long {
            if (!hasRemaining()) return 0L
            val len = readUnsignedByte().coerceIn(0, 8)
            var value = 0L
            repeat(len) {
                if (!hasRemaining()) return value
                value = (value shl 8) or readUnsignedByte().toLong()
            }
            return value
        }

        fun readIntegerValue(): Int {
            if (!hasRemaining()) return 0
            val next = peekUnsignedByte()
            return if (next >= 0x80) {
                readUnsignedByte() and 0x7F
            } else {
                readLongInteger().toInt()
            }
        }

        fun readTextString(): String {
            if (!hasRemaining()) return ""
            if (peekUnsignedByte() == 0x7F) {
                readUnsignedByte() // Quote escape
            }
            val buf = ByteArrayOutputStream()
            while (hasRemaining()) {
                val b = readUnsignedByte()
                if (b == 0x00) break
                buf.write(b)
            }
            return buf.toString(StandardCharsets.UTF_8.name())
        }

        fun readQuotedOrTextString(): String {
            if (!hasRemaining()) return ""
            if (peekUnsignedByte() == 0x22) {
                readUnsignedByte()
            }
            return readTextString()
        }

        fun readEncodedStringValue(): String {
            if (!hasRemaining()) return ""
            val first = peekUnsignedByte()
            return if (first in 0..31) {
                val len = readValueLength()
                val sub = PduReader(readExactBytes(len))
                val mib = sub.readIntegerValue()
                val charset = runCatching { Charset.forName(mibEnumToCharset(mib)) }
                    .getOrDefault(StandardCharsets.UTF_8)
                val raw = sub.readRemainingBytes()
                val trimmedLen = if (raw.isNotEmpty() && raw.last() == 0.toByte()) raw.size - 1 else raw.size
                String(raw, 0, trimmedLen, charset)
            } else {
                readTextString()
            }
        }
    }
}
