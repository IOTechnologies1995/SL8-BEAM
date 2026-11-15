package com.example.data.remote

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.model.AttachmentItem
import com.example.model.EmailBridgeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class RemoteEmailMessage(
    val uid: String,
    val messageId: String,
    val fromName: String,
    val fromAddress: String,
    val subject: String,
    val body: String,
    val timestamp: Long
)

class EmailBridgeService {

    suspend fun verifyCredentials(config: EmailBridgeConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.emailAddress.contains("@")) { "Enter a valid email address." }
            require(config.password.isNotBlank()) { "Enter your email password or App Password." }
            require(config.smtpHost.isNotBlank() && config.imapHost.isNotBlank()) {
                "Enter both SMTP and IMAP server hostnames."
            }

            // 1. Verify IMAP login
            connectImap(config) { reader, writer ->
                sendImapCmd(writer, reader, "A001", "LOGIN ${quoteImap(config.emailAddress)} ${quoteImap(config.password)}")
                sendImapCmd(writer, reader, "A002", "SELECT INBOX")
                runCatching { sendImapCmd(writer, reader, "A003", "LOGOUT") }
            }

            // 2. Verify SMTP auth
            connectSmtp(config) { reader, writer ->
                smtpAuthenticate(reader, writer, config)
                writeSmtpLine(writer, "QUIT")
                readSmtpResponse(reader)
            }

            "Verified IMAP (${config.imapHost}) & SMTP (${config.smtpHost})"
        }
    }

    suspend fun sendEmail(
        context: Context,
        config: EmailBridgeConfig,
        toAddresses: List<String>,
        subject: String,
        body: String,
        attachments: List<AttachmentItem>
    ): Result<String> = withContext(Dispatchers.IO) {
        val attempt: () -> String = {
            val cleanRecipients = toAddresses.map { it.trim() }.filter { it.contains("@") }
            require(cleanRecipients.isNotEmpty()) { "Add at least one valid recipient email address." }
            require(config.emailAddress.contains("@") && config.password.isNotBlank()) {
                "Configure your Email account (SMTP/IMAP) in Nexus first."
            }

            val messageId = "<beam-${UUID.randomUUID()}@${config.emailAddress.substringAfter('@')}>"
            val rfcDate = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(Date())
            val cleanSubject = subject.trim().ifBlank { "BEAM Transmission" }

            connectSmtp(config) { reader, writer ->
                smtpAuthenticate(reader, writer, config)

                writeSmtpLine(writer, "MAIL FROM:<${config.emailAddress}>")
                expectSmtpCode(readSmtpResponse(reader), 250)

                cleanRecipients.forEach { rcpt ->
                    writeSmtpLine(writer, "RCPT TO:<$rcpt>")
                    val code = readSmtpResponse(reader).first
                    if (code !in listOf(250, 251)) {
                        error("SMTP rejected recipient $rcpt (code $code)")
                    }
                }

                writeSmtpLine(writer, "DATA")
                expectSmtpCode(readSmtpResponse(reader), 354)

                val mimePayload = buildMimeMessage(
                    context = context,
                    fromAddress = config.emailAddress,
                    fromName = config.displayName.ifBlank { "BEAM" },
                    toAddresses = cleanRecipients,
                    subject = cleanSubject,
                    dateHeader = rfcDate,
                    messageId = messageId,
                    body = body,
                    attachments = attachments
                )

                mimePayload.lineSequence().forEach { line ->
                    val safeLine = if (line.startsWith(".")) ".$line" else line
                    writer.print("$safeLine\r\n")
                }
                writer.print(".\r\n")
                writer.flush()
                expectSmtpCode(readSmtpResponse(reader), 250)

                writeSmtpLine(writer, "QUIT")
                readSmtpResponse(reader)
            }
            messageId
        }
        val first = runCatching(attempt)
        if (first.exceptionOrNull() is java.io.IOException) {
            kotlinx.coroutines.delay(350L)
            runCatching(attempt)
        } else {
            first
        }
    }

    suspend fun fetchInboxEmails(
        config: EmailBridgeConfig,
        limit: Int = 15
    ): Result<List<RemoteEmailMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            require(config.emailAddress.contains("@") && config.password.isNotBlank()) {
                "Configure Email credentials in Nexus to sync inbox."
            }
            val result = mutableListOf<RemoteEmailMessage>()
            connectImap(config) { reader, writer ->
                sendImapCmd(writer, reader, "A001", "LOGIN ${quoteImap(config.emailAddress)} ${quoteImap(config.password)}")
                val selectLines = sendImapCmd(writer, reader, "A002", "SELECT INBOX")
                val existsCount = selectLines.firstNotNullOfOrNull { line ->
                    Regex("\\*\\s+(\\d+)\\s+EXISTS", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                } ?: 0

                if (existsCount > 0) {
                    val startSeq = (existsCount - limit + 1).coerceAtLeast(1)
                    val fetchLines = sendImapCmd(
                        writer,
                        reader,
                        "A003",
                        "FETCH $startSeq:$existsCount (UID FLAGS BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE MESSAGE-ID)] BODY.PEEK[1])"
                    )
                    result.addAll(parseImapFetchResponses(fetchLines))
                }
                runCatching { sendImapCmd(writer, reader, "A004", "LOGOUT") }
            }
            result
        }
    }

    private fun connectSmtp(
        config: EmailBridgeConfig,
        block: (BufferedReader, PrintWriter) -> Unit
    ) {
        val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val baseSocket = if (config.smtpUseImplicitTls) {
            sslFactory.createSocket() as SSLSocket
        } else {
            Socket()
        }
        baseSocket.connect(InetSocketAddress(config.smtpHost, config.smtpPort), 15_000)
        baseSocket.soTimeout = 20_000

        var activeSocket: Socket = baseSocket
        var reader = BufferedReader(InputStreamReader(BufferedInputStream(activeSocket.getInputStream()), Charsets.UTF_8))
        var writer = PrintWriter(OutputStreamWriter(BufferedOutputStream(activeSocket.getOutputStream()), Charsets.UTF_8), false)

        try {
            expectSmtpCode(readSmtpResponse(reader), 220)
            writeSmtpLine(writer, "EHLO beam.local")
            val ehloResp = readSmtpResponse(reader)
            expectSmtpCode(ehloResp, 250)

            if (!config.smtpUseImplicitTls && ehloResp.second.contains("STARTTLS", ignoreCase = true)) {
                writeSmtpLine(writer, "STARTTLS")
                expectSmtpCode(readSmtpResponse(reader), 220)
                val upgraded = sslFactory.createSocket(
                    activeSocket,
                    config.smtpHost,
                    config.smtpPort,
                    true
                ) as SSLSocket
                upgraded.startHandshake()
                activeSocket = upgraded
                reader = BufferedReader(InputStreamReader(BufferedInputStream(activeSocket.getInputStream()), Charsets.UTF_8))
                writer = PrintWriter(OutputStreamWriter(BufferedOutputStream(activeSocket.getOutputStream()), Charsets.UTF_8), false)

                writeSmtpLine(writer, "EHLO beam.local")
                expectSmtpCode(readSmtpResponse(reader), 250)
            }

            block(reader, writer)
        } finally {
            runCatching { activeSocket.close() }
        }
    }

    private fun smtpAuthenticate(
        reader: BufferedReader,
        writer: PrintWriter,
        config: EmailBridgeConfig
    ) {
        writeSmtpLine(writer, "AUTH LOGIN")
        val (code, _) = readSmtpResponse(reader)
        if (code == 334) {
            writeSmtpLine(writer, encodeBase64(config.emailAddress.toByteArray(Charsets.UTF_8)))
            expectSmtpCode(readSmtpResponse(reader), 334)
            writeSmtpLine(writer, encodeBase64(config.password.toByteArray(Charsets.UTF_8)))
            expectSmtpCode(readSmtpResponse(reader), 235)
        } else {
            val plainToken = "\u0000${config.emailAddress}\u0000${config.password}"
            writeSmtpLine(writer, "AUTH PLAIN ${encodeBase64(plainToken.toByteArray(Charsets.UTF_8))}")
            expectSmtpCode(readSmtpResponse(reader), 235)
        }
    }

    private fun writeSmtpLine(writer: PrintWriter, line: String) {
        writer.print("$line\r\n")
        writer.flush()
    }

    private fun readSmtpResponse(reader: BufferedReader): Pair<Int, String> {
        val sb = StringBuilder()
        var code = 0
        while (true) {
            val line = reader.readLine() ?: error("SMTP server closed connection unexpectedly.")
            sb.appendLine(line)
            if (line.length >= 3 && line.take(3).all { it.isDigit() }) {
                code = line.take(3).toInt()
                if (line.length == 3 || line[3] == ' ') break
            } else {
                break
            }
        }
        return code to sb.toString()
    }

    private fun expectSmtpCode(resp: Pair<Int, String>, expected: Int) {
        if (resp.first != expected) {
            error("SMTP error ${resp.first}: ${resp.second.trim().take(180)}")
        }
    }

    private fun buildMimeMessage(
        context: Context,
        fromAddress: String,
        fromName: String,
        toAddresses: List<String>,
        subject: String,
        dateHeader: String,
        messageId: String,
        body: String,
        attachments: List<AttachmentItem>
    ): String {
        val sb = StringBuilder()
        sb.append("From: \"$fromName\" <$fromAddress>\r\n")
        sb.append("To: ${toAddresses.joinToString(", ")}\r\n")
        sb.append("Subject: $subject\r\n")
        sb.append("Date: $dateHeader\r\n")
        sb.append("Message-ID: $messageId\r\n")
        sb.append("MIME-Version: 1.0\r\n")

        if (attachments.isEmpty()) {
            sb.append("Content-Type: text/plain; charset=UTF-8\r\n")
            sb.append("Content-Transfer-Encoding: base64\r\n\r\n")
            sb.append(chunkBase64(encodeBase64(body.toByteArray(Charsets.UTF_8))))
        } else {
            val boundary = "----BEAM_${UUID.randomUUID().toString().replace("-", "")}"
            sb.append("Content-Type: multipart/mixed; boundary=\"$boundary\"\r\n\r\n")

            sb.append("--$boundary\r\n")
            sb.append("Content-Type: text/plain; charset=UTF-8\r\n")
            sb.append("Content-Transfer-Encoding: base64\r\n\r\n")
            sb.append(chunkBase64(encodeBase64(body.ifBlank { "Attachment transmission via BEAM" }.toByteArray(Charsets.UTF_8))))
            sb.append("\r\n")

            attachments.forEach { item ->
                val bytes = readAttachmentBytes(context, Uri.parse(item.uriString))
                if (bytes != null) {
                    val mime = item.mimeType.ifBlank { "application/octet-stream" }
                    val safeName = item.displayName.replace("\"", "")
                    sb.append("--$boundary\r\n")
                    sb.append("Content-Type: $mime; name=\"$safeName\"\r\n")
                    sb.append("Content-Disposition: attachment; filename=\"$safeName\"\r\n")
                    sb.append("Content-Transfer-Encoding: base64\r\n\r\n")
                    sb.append(chunkBase64(encodeBase64(bytes)))
                    sb.append("\r\n")
                }
            }
            sb.append("--$boundary--\r\n")
        }
        return sb.toString()
    }

    private fun connectImap(
        config: EmailBridgeConfig,
        block: (BufferedReader, PrintWriter) -> Unit
    ) {
        val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
        val socket = sslFactory.createSocket() as SSLSocket
        socket.connect(InetSocketAddress(config.imapHost, config.imapPort), 15_000)
        socket.soTimeout = 20_000
        socket.startHandshake()
        try {
            val reader = BufferedReader(InputStreamReader(BufferedInputStream(socket.getInputStream()), Charsets.UTF_8))
            val writer = PrintWriter(OutputStreamWriter(BufferedOutputStream(socket.getOutputStream()), Charsets.UTF_8), false)
            val greeting = reader.readLine() ?: error("IMAP server closed connection.")
            if (!greeting.startsWith("*")) error("Unexpected IMAP greeting: $greeting")
            block(reader, writer)
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun sendImapCmd(
        writer: PrintWriter,
        reader: BufferedReader,
        tag: String,
        command: String
    ): List<String> {
        writer.print("$tag $command\r\n")
        writer.flush()
        val lines = mutableListOf<String>()
        while (true) {
            val line = reader.readLine() ?: error("IMAP stream ended before tag $tag completion.")
            lines.add(line)
            if (line.startsWith("$tag ")) {
                if (!line.startsWith("$tag OK", ignoreCase = true)) {
                    error("IMAP command failed: ${line.take(180)}")
                }
                break
            }
        }
        return lines
    }

    private fun parseImapFetchResponses(lines: List<String>): List<RemoteEmailMessage> {
        val results = mutableListOf<RemoteEmailMessage>()
        val rawBlock = lines.joinToString("\n")
        val sections = rawBlock.split(Regex("(?=\\*\\s+\\d+\\s+FETCH\\s+\\()"))
        for (sec in sections) {
            if (!sec.contains("FETCH")) continue
            val uid = Regex("UID\\s+(\\d+)", RegexOption.IGNORE_CASE).find(sec)?.groupValues?.getOrNull(1)
                ?: continue
            val fromLine = extractHeader(sec, "From")
            val subjectLine = extractHeader(sec, "Subject").ifBlank { "(No Subject)" }
            val dateLine = extractHeader(sec, "Date")
            val msgId = extractHeader(sec, "Message-ID").ifBlank { "imap-uid-$uid" }

            val (fromName, fromAddr) = parseFromField(fromLine)
            val bodyStartIdx = sec.indexOf("BODY[1]")
            val rawBody = if (bodyStartIdx >= 0) {
                val afterBrace = sec.substring(bodyStartIdx)
                val firstNewline = afterBrace.indexOf('\n')
                if (firstNewline >= 0) {
                    afterBrace.substring(firstNewline + 1)
                        .substringBeforeLast(")")
                        .replace(Regex("<[^>]+>"), " ")
                        .replace(Regex("\\s+"), " ")
                        .trim()
                } else ""
            } else ""

            val ts = parseEmailDate(dateLine)
            results.add(
                RemoteEmailMessage(
                    uid = uid,
                    messageId = msgId,
                    fromName = fromName,
                    fromAddress = fromAddr,
                    subject = subjectLine,
                    body = rawBody.ifBlank { subjectLine },
                    timestamp = ts
                )
            )
        }
        return results
    }

    private fun extractHeader(text: String, name: String): String {
        val match = Regex("^$name:\\s*(.+)$", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            .find(text)
        return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }

    private fun parseFromField(from: String): Pair<String, String> {
        val angleMatch = Regex("^(.*)<([^>]+)>$").find(from.trim())
        return if (angleMatch != null) {
            val name = angleMatch.groupValues[1].trim().trim('"').ifBlank { angleMatch.groupValues[2] }
            val addr = angleMatch.groupValues[2].trim()
            name to addr
        } else {
            val clean = from.trim().ifBlank { "Unknown Sender" }
            clean to clean
        }
    }

    private fun parseEmailDate(dateStr: String): Long {
        if (dateStr.isBlank()) return System.currentTimeMillis()
        val formats = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "dd MMM yyyy HH:mm:ss Z",
            "EEE, d MMM yyyy HH:mm:ss z"
        )
        for (fmt in formats) {
            val parsed = runCatching {
                SimpleDateFormat(fmt, Locale.US).parse(dateStr)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return System.currentTimeMillis()
    }

    private fun quoteImap(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun encodeBase64(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.NO_WRAP)

    private fun chunkBase64(b64: String): String =
        b64.chunked(76).joinToString("\r\n")

    private fun readAttachmentBytes(context: Context, uri: Uri, maxBytes: Int = 10 * 1024 * 1024): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    if (total + r > maxBytes) error("Email attachment exceeds 10 MB limit.")
                    out.write(buf, 0, r)
                    total += r
                }
                out.toByteArray()
            }
        }.getOrNull()
    }
}
