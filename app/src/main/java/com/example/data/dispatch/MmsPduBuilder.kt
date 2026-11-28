package com.example.data.dispatch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.model.AttachmentItem
import com.example.model.RecipientInfo
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Builds spec-compliant OMA MMS (WAP-209 / WAP-230) m-send-req binary PDU files using
 * application/vnd.wap.multipart.related + SMIL + standard WSP content-type tokens so BEAM
 * can reliably transmit photos, compressed videos, and true multi-recipient Group MMS
 * natively via SmsManager.sendMultimediaMessage.
 */
object MmsPduBuilder {

    const val DEFAULT_CARRIER_MAX_MMS_BYTES = 600 * 1024
    private const val MIN_CARRIER_MAX_MMS_BYTES = 280 * 1024
    private const val MAX_CARRIER_MAX_MMS_BYTES = 1024 * 1024
    private const val PDU_HEADER_RESERVE_BYTES = 28 * 1024
    private const val DEFAULT_EXPIRY_SECONDS = 7L * 24L * 60L * 60L // 7 days

    fun writeSendReqPduToFile(
        context: Context,
        messageId: String,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>,
        maxMmsBytes: Int = DEFAULT_CARRIER_MAX_MMS_BYTES
    ): Result<Uri> = runCatching {
        val pduBytes = buildSendReqPdu(
            context = context,
            transactionId = messageId.replace("-", "").take(20).ifBlank { System.currentTimeMillis().toString() },
            recipients = recipients,
            body = body,
            attachments = attachments,
            maxMmsBytes = maxMmsBytes
        )
        val outDir = File(context.filesDir, "mms_out").apply { mkdirs() }
        val pduFile = File(outDir, "send_${messageId}.pdu")
        FileOutputStream(pduFile).use {
            it.write(pduBytes)
            it.flush()
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pduFile)
    }

    fun buildSendReqPdu(
        context: Context,
        transactionId: String,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>,
        maxMmsBytes: Int = DEFAULT_CARRIER_MAX_MMS_BYTES
    ): ByteArray {
        val cleanNumbers = recipients.mapNotNull { rec ->
            DirectSmsDispatcher.normalizeDestinationAddress(rec.address).takeIf { it.isNotBlank() }
        }.distinct()
        require(cleanNumbers.isNotEmpty()) { "At least one valid phone number is required for MMS." }

        val effectiveMaxBytes = maxMmsBytes.coerceIn(MIN_CARRIER_MAX_MMS_BYTES, MAX_CARRIER_MAX_MMS_BYTES)
        val bodyBytes = if (body.isNotBlank()) body.toByteArray(Charsets.UTF_8) else ByteArray(0)
        val attachmentCount = attachments.size.coerceAtLeast(1)
        val totalAttachmentBudget = (effectiveMaxBytes - PDU_HEADER_RESERVE_BYTES - bodyBytes.size)
            .coerceAtLeast(120 * 1024)
        val perAttachmentBudget = (totalAttachmentBudget / attachmentCount).coerceAtLeast(96 * 1024)

        val mediaParts = mutableListOf<MmsPart>()
        if (bodyBytes.isNotEmpty()) {
            mediaParts.add(
                MmsPart(
                    contentType = "text/plain",
                    wellKnownCode = 0x03,
                    name = "text_0.txt",
                    contentId = "<text_0.txt>",
                    data = bodyBytes,
                    isUtf8Text = true,
                    smilTag = "text"
                )
            )
        }

        attachments.forEachIndexed { index, item ->
            val loaded = loadAndFitAttachmentPayload(context, item, perAttachmentBudget)
            val safeName = sanitizePartFilename(item.displayName, loaded.mimeType, index)
            val cid = "<part_${index}_$safeName>"
            val wkCode = wellKnownCodeForMime(loaded.mimeType)
            val smilTag = when {
                loaded.mimeType.startsWith("image/") -> "img"
                loaded.mimeType.startsWith("video/") -> "video"
                loaded.mimeType.startsWith("audio/") -> "audio"
                else -> "ref"
            }
            mediaParts.add(
                MmsPart(
                    contentType = loaded.mimeType,
                    wellKnownCode = wkCode,
                    name = safeName,
                    contentId = cid,
                    data = loaded.bytes,
                    isUtf8Text = false,
                    smilTag = smilTag
                )
            )
        }
        require(mediaParts.isNotEmpty()) { "Message text or readable media attachment is required for MMS." }

        // Build SMIL presentation part (required by major carriers & iOS/Android group MMS)
        val smilXml = buildSmilDocument(mediaParts)
        val smilPart = MmsPart(
            contentType = "application/smil",
            wellKnownCode = 0x3E,
            name = "0.smil",
            contentId = "<0.smil>",
            data = smilXml.toByteArray(Charsets.UTF_8),
            isUtf8Text = false,
            smilTag = null
        )
        val allParts = listOf(smilPart) + mediaParts

        val out = ByteArrayOutputStream()

        // 1. X-Mms-Message-Type (0x8C) -> m-send-req (0x80)
        out.write(0x8C)
        out.write(0x80)

        // 2. X-Mms-Transaction-Id (0x98) -> Text-string
        out.write(0x98)
        writeTextString(out, transactionId)

        // 3. X-Mms-MMS-Version (0x8D) -> v1.2 (0x92)
        out.write(0x8D)
        out.write(0x92)

        // 4. Date (0x85) -> Long-integer epoch seconds
        out.write(0x85)
        writeLongInteger(out, System.currentTimeMillis() / 1000L)

        // 5. From (0x89) -> Value-length 1, Insert-address-token (0x81)
        out.write(0x89)
        out.write(0x01)
        out.write(0x81)

        // 6. To (0x97) -> Encoded-string-value for EVERY recipient (powers Group MMS too!)
        cleanNumbers.forEach { num ->
            val addr = if (num.contains("/")) num else "$num/TYPE=PLMN"
            out.write(0x97)
            writeTextString(out, addr)
        }

        // 7. X-Mms-Message-Class (0x8A) -> Personal (0x80)
        out.write(0x8A)
        out.write(0x80)

        // 8. X-Mms-Expiry (0x88) -> Relative-token (0x81) + Long-integer (7 days)
        val expiryPayload = ByteArrayOutputStream().apply {
            write(0x81) // Relative-token
            writeLongInteger(this, DEFAULT_EXPIRY_SECONDS)
        }.toByteArray()
        out.write(0x88)
        writeValueLength(out, expiryPayload.size)
        out.write(expiryPayload)

        // 9. X-Mms-Delivery-Report (0x86) -> No (0x81)
        out.write(0x86)
        out.write(0x81)

        // 10. X-Mms-Read-Report (0x90) -> No (0x81)
        out.write(0x90)
        out.write(0x81)

        // 11. Content-Type (0x84) -> ALWAYS last header:
        // application/vnd.wap.multipart.related (0x33 | 0x80 = 0xB3)
        // with Type (0x89) = "application/smil\0" and Start (0x8A) = "<0.smil>\0"
        val topCtBytes = ByteArrayOutputStream().apply {
            write(0xB3) // application/vnd.wap.multipart.related
            write(0x89) // Type parameter
            writeTextString(this, "application/smil")
            write(0x8A) // Start parameter
            writeTextString(this, "<0.smil>")
        }.toByteArray()
        out.write(0x84)
        writeValueLength(out, topCtBytes.size)
        out.write(topCtBytes)

        // 12. Multipart Body: nEntries (uintvar) followed by parts
        writeUintvar(out, allParts.size)
        allParts.forEach { part ->
            val headers = buildPartHeaders(part)
            writeUintvar(out, headers.size)
            writeUintvar(out, part.data.size)
            out.write(headers)
            out.write(part.data)
        }

        return out.toByteArray()
    }

    private data class FittedAttachment(
        val bytes: ByteArray,
        val mimeType: String
    )

    private data class MmsPart(
        val contentType: String,
        val wellKnownCode: Int?,
        val name: String,
        val contentId: String,
        val data: ByteArray,
        val isUtf8Text: Boolean,
        val smilTag: String?
    )

    private fun buildSmilDocument(parts: List<MmsPart>): String {
        val bodyTags = parts.joinToString("") { part ->
            val tag = part.smilTag ?: return@joinToString ""
            val safeSrc = part.name.replace("\"", "")
            when (tag) {
                "img" -> "<img src=\"$safeSrc\" region=\"Image\"/>"
                "video" -> "<video src=\"$safeSrc\" region=\"Image\"/>"
                "audio" -> "<audio src=\"$safeSrc\"/>"
                "text" -> "<text src=\"$safeSrc\" region=\"Text\"/>"
                else -> "<ref src=\"$safeSrc\"/>"
            }
        }
        return "<smil><head><layout><root-layout/>" +
            "<region id=\"Image\" fit=\"meet\" top=\"0\" left=\"0\" height=\"80%\" width=\"100%\"/>" +
            "<region id=\"Text\" top=\"80%\" left=\"0\" height=\"20%\" width=\"100%\"/>" +
            "</layout></head><body><par dur=\"5000ms\">$bodyTags</par></body></smil>"
    }

    private fun buildPartHeaders(part: MmsPart): ByteArray {
        val headerOut = ByteArrayOutputStream()

        // Content-Type with parameters (Charset for UTF-8 text, Name for all parts)
        val ctBytes = ByteArrayOutputStream().apply {
            if (part.wellKnownCode != null) {
                write(part.wellKnownCode or 0x80)
            } else {
                writeTextString(this, part.contentType)
            }
            if (part.isUtf8Text) {
                write(0x81) // Charset well-known parameter
                write(0xEA) // UTF-8 MIBenum 106 (106 | 0x80)
            }
            write(0x85) // Name parameter
            writeTextString(this, part.name)
        }.toByteArray()
        writeValueLength(headerOut, ctBytes.size)
        headerOut.write(ctBytes)

        // Content-ID (0x40 | 0x80 = 0xC0) -> Quoted-string (0x22 + "<id>" + 0x00)
        headerOut.write(0xC0)
        headerOut.write(0x22)
        writeTextString(headerOut, part.contentId)

        // Content-Location (0x0E | 0x80 = 0x8E) -> Text-string filename
        headerOut.write(0x8E)
        writeTextString(headerOut, part.name)

        return headerOut.toByteArray()
    }

    private fun loadAndFitAttachmentPayload(
        context: Context,
        item: AttachmentItem,
        budgetBytes: Int
    ): FittedAttachment {
        val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
            ?: throw IllegalStateException("Attachment URI is invalid: ${item.displayName}")

        if (item.isVideo) {
            val fittedVideo = MmsVideoCompressor.compressVideoForMms(context, uri, budgetBytes)
                ?: throw IllegalStateException(
                    "Video '${item.displayName}' is too large for carrier MMS (limit ~${budgetBytes / 1024} KB). Try a shorter clip."
                )
            val videoMime = when {
                item.mimeType.equals("video/3gpp", ignoreCase = true) -> "video/3gpp"
                else -> "video/mp4"
            }
            return FittedAttachment(fittedVideo, videoMime)
        }

        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: throw IllegalStateException("Could not read attachment: ${item.displayName}")

        if (raw.isEmpty()) {
            throw IllegalStateException("Attachment is empty: ${item.displayName}")
        }

        if (item.isImage) {
            // Preserve animated GIFs when they already fit under the carrier MMS budget
            if (item.mimeType.equals("image/gif", ignoreCase = true) && raw.size <= budgetBytes) {
                return FittedAttachment(raw, "image/gif")
            }
            val compressed = compressImageToFit(raw, budgetBytes)
            return FittedAttachment(compressed, "image/jpeg")
        }

        if (raw.size > budgetBytes) {
            throw IllegalStateException(
                "File '${item.displayName}' (${raw.size / 1024} KB) exceeds carrier MMS limit (~${budgetBytes / 1024} KB)."
            )
        }
        return FittedAttachment(raw, item.mimeType.ifBlank { "application/octet-stream" })
    }

    private fun compressImageToFit(rawBytes: ByteArray, maxBytes: Int): ByteArray {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return rawBytes

            val rotationDegrees = readExifRotation(rawBytes)
            val dimensionSteps = listOf(1280, 960, 720, 480)
            var bestBytes: ByteArray? = null

            for (maxDim in dimensionSteps) {
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                    ?: continue
                val oriented = applyRotationAndMaxDim(decoded, rotationDegrees, maxDim)
                if (oriented !== decoded) decoded.recycle()

                try {
                    var quality = 85
                    while (quality >= 35) {
                        val baos = ByteArrayOutputStream()
                        oriented.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                        val candidate = baos.toByteArray()
                        bestBytes = candidate
                        if (candidate.size <= maxBytes) {
                            return candidate
                        }
                        quality -= 15
                    }
                } finally {
                    oriented.recycle()
                }
            }
            bestBytes ?: rawBytes
        }.getOrElse { rawBytes }
    }

    private fun readExifRotation(rawBytes: ByteArray): Int = runCatching {
        val exif = ExifInterface(ByteArrayInputStream(rawBytes))
        when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    private fun applyRotationAndMaxDim(source: Bitmap, rotationDegrees: Int, maxDim: Int): Bitmap {
        val longest = maxOf(source.width, source.height).coerceAtLeast(1)
        val scale = if (longest > maxDim) maxDim.toFloat() / longest else 1f
        if (rotationDegrees == 0 && scale >= 0.99f) return source
        val matrix = Matrix().apply {
            if (scale < 0.99f) postScale(scale, scale)
            if (rotationDegrees != 0) postRotate(rotationDegrees.toFloat())
        }
        return runCatching {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        }.getOrDefault(source)
    }

    private fun wellKnownCodeForMime(mimeType: String): Int? = when (mimeType.lowercase()) {
        "text/plain" -> 0x03
        "image/gif" -> 0x1D
        "image/jpeg" -> 0x1E
        "image/png" -> 0x21
        "application/smil" -> 0x3E
        else -> null
    }

    private fun sanitizePartFilename(rawName: String, mimeType: String, index: Int): String {
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: when (mimeType.lowercase()) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                "image/gif" -> "gif"
                "video/mp4" -> "mp4"
                "video/3gpp" -> "3gp"
                "audio/mpeg" -> "mp3"
                else -> "bin"
            }
        val base = rawName
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(24)
            .ifBlank { "media_$index" }
        return "$base.$ext"
    }

    private fun writeTextString(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        if (bytes.isNotEmpty() && (bytes[0].toInt() and 0xFF) >= 0x80) {
            out.write(0x7F)
        }
        out.write(bytes)
        out.write(0x00)
    }

    private fun writeLongInteger(out: ByteArrayOutputStream, value: Long) {
        val buf = ByteArray(8)
        var v = value
        var len = 0
        do {
            buf[len++] = (v and 0xFF).toByte()
            v = v ushr 8
        } while (v != 0L && len < 8)
        out.write(len)
        for (i in len - 1 downTo 0) {
            out.write(buf[i].toInt() and 0xFF)
        }
    }

    private fun writeValueLength(out: ByteArrayOutputStream, length: Int) {
        if (length < 31) {
            out.write(length)
        } else {
            out.write(31)
            writeUintvar(out, length)
        }
    }

    private fun writeUintvar(out: ByteArrayOutputStream, value: Int) {
        var v = value
        val buf = ByteArray(5)
        var idx = 0
        do {
            buf[idx++] = (v and 0x7F).toByte()
            v = v ushr 7
        } while (v != 0)
        for (i in idx - 1 downTo 0) {
            var b = buf[i].toInt() and 0x7F
            if (i > 0) b = b or 0x80
            out.write(b)
        }
    }
}
