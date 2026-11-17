package com.example.data.dispatch

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.model.AttachmentItem
import com.example.model.RecipientInfo
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

/**
 * Builds spec-compliant OMA MMS (WAP-209) m-send-req binary PDU files so BEAM can
 * transmit carrier MMS photo/media payloads natively via SmsManager.sendMultimediaMessage
 * without launching an external messaging app.
 */
object MmsPduBuilder {

    private const val MAX_IMAGE_BYTES = 500 * 1024
    private const val MAX_DIMENSION_PX = 1600

    fun writeSendReqPduToFile(
        context: Context,
        messageId: String,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>
    ): Result<Uri> = runCatching {
        val pduBytes = buildSendReqPdu(
            context = context,
            transactionId = messageId.take(24).ifBlank { System.currentTimeMillis().toString() },
            recipients = recipients,
            body = body,
            attachments = attachments
        )
        val outDir = File(context.filesDir, "mms_out").apply { mkdirs() }
        val pduFile = File(outDir, "send_${messageId}.pdu")
        FileOutputStream(pduFile).use { it.write(pduBytes) }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pduFile)
    }

    fun buildSendReqPdu(
        context: Context,
        transactionId: String,
        recipients: List<RecipientInfo>,
        body: String,
        attachments: List<AttachmentItem>
    ): ByteArray {
        val cleanNumbers = recipients.mapNotNull { rec ->
            DirectSmsDispatcher.normalizeDestinationAddress(rec.address).takeIf { it.isNotBlank() }
        }.distinct()
        require(cleanNumbers.isNotEmpty()) { "At least one valid phone number is required for MMS." }

        val out = ByteArrayOutputStream()

        // 1. X-Mms-Message-Type (0x0C + 0x80 = 0x8C) -> m-send-req (0x80)
        out.write(0x8C)
        out.write(0x80)

        // 2. X-Mms-Transaction-Id (0x18 + 0x80 = 0x98) -> Text-string
        out.write(0x98)
        writeTextString(out, transactionId)

        // 3. X-Mms-MMS-Version (0x0D + 0x80 = 0x8D) -> v1.2 (0x92)
        out.write(0x8D)
        out.write(0x92)

        // 4. From (0x09 + 0x80 = 0x89) -> Value-length 1, Insert-address-token (0x81)
        out.write(0x89)
        out.write(0x01)
        out.write(0x81)

        // 5. To (0x17 + 0x80 = 0x97) -> Encoded-string-value for each recipient
        cleanNumbers.forEach { num ->
            val addr = if (num.contains("/")) num else "$num/TYPE=PLMN"
            out.write(0x97)
            writeTextString(out, addr)
        }

        // 6. Content-Type (0x04 + 0x80 = 0x84) -> application/vnd.wap.multipart.mixed (0x23 + 0x80 = 0xA3)
        out.write(0x84)
        out.write(0xA3)

        // Build multipart entries
        val parts = mutableListOf<MmsPart>()
        if (body.isNotBlank()) {
            parts.add(
                MmsPart(
                    contentType = "text/plain",
                    name = "body.txt",
                    data = body.toByteArray(Charsets.UTF_8),
                    isUtf8Text = true
                )
            )
        }

        attachments.forEachIndexed { index, item ->
            val bytes = loadAttachmentPayload(context, item)
            if (bytes != null && bytes.isNotEmpty()) {
                val effectiveMime = if (item.isImage) "image/jpeg" else item.mimeType.ifBlank { "application/octet-stream" }
                val cleanName = item.displayName.ifBlank { "media_$index" }
                parts.add(
                    MmsPart(
                        contentType = effectiveMime,
                        name = cleanName,
                        data = bytes,
                        isUtf8Text = false
                    )
                )
            }
        }
        require(parts.isNotEmpty()) { "Attachment could not be read for MMS transmission." }

        // 7. Multipart Body: nEntries (uintvar) followed by parts
        writeUintvar(out, parts.size)
        parts.forEach { part ->
            val headers = buildPartHeaders(part)
            writeUintvar(out, headers.size)
            writeUintvar(out, part.data.size)
            out.write(headers)
            out.write(part.data)
        }

        return out.toByteArray()
    }

    private data class MmsPart(
        val contentType: String,
        val name: String,
        val data: ByteArray,
        val isUtf8Text: Boolean
    )

    private fun buildPartHeaders(part: MmsPart): ByteArray {
        val headerOut = ByteArrayOutputStream()
        if (part.isUtf8Text) {
            // Content-Type value with Charset UTF-8 parameter (106):
            // Text-string "text/plain\0" + Charset (0x81) + Integer (0x80 | 106 = 0xEA)
            val ctBytes = ByteArrayOutputStream().apply {
                writeTextString(this, "text/plain")
                write(0x81) // Charset well-known parameter
                write(0xEA) // UTF-8 MIBenum 106 as Short-integer (106 | 0x80)
            }.toByteArray()
            writeValueLength(headerOut, ctBytes.size)
            headerOut.write(ctBytes)
        } else {
            writeTextString(headerOut, part.contentType)
        }

        // Content-Location header (0x0E + 0x80 = 0x8E) + filename
        headerOut.write(0x8E)
        writeTextString(headerOut, part.name)
        return headerOut.toByteArray()
    }

    private fun loadAttachmentPayload(context: Context, item: AttachmentItem): ByteArray? {
        val uri = runCatching { Uri.parse(item.uriString) }.getOrNull() ?: return null
        val raw = runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return null

        if (!item.isImage) return raw
        return compressImageForMms(raw)
    }

    private fun compressImageForMms(rawBytes: ByteArray): ByteArray {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return rawBytes

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_DIMENSION_PX ||
                bounds.outHeight / sampleSize > MAX_DIMENSION_PX
            ) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return rawBytes

            try {
                var quality = 88
                var resultBytes: ByteArray
                do {
                    val baos = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                    resultBytes = baos.toByteArray()
                    quality -= 12
                } while (resultBytes.size > MAX_IMAGE_BYTES && quality >= 40)
                resultBytes
            } finally {
                bitmap.recycle()
            }
        }.getOrElse { rawBytes }
    }

    private fun writeTextString(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        // Per WSP encoding, prepend 0x7F quote if first octet >= 0x80
        if (bytes.isNotEmpty() && (bytes[0].toInt() and 0xFF) >= 0x80) {
            out.write(0x7F)
        }
        out.write(bytes)
        out.write(0x00)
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
