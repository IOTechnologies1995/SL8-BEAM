package com.example.data.remote

import android.content.Context
import android.net.Uri
import com.example.model.AttachmentItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

@Serializable
data class DiscordWebhookInfo(
    val id: String = "",
    val name: String = "Discord Webhook",
    @SerialName("channel_id") val channelId: String = "",
    @SerialName("guild_id") val guildId: String = ""
)

@Serializable
data class DiscordAuthor(
    val id: String = "",
    val username: String = "Discord User",
    @SerialName("global_name") val globalName: String? = null,
    val bot: Boolean = false
)

@Serializable
data class DiscordRemoteAttachment(
    val id: String = "",
    val filename: String = "attachment",
    val size: Long = 0L,
    val url: String = "",
    @SerialName("content_type") val contentType: String? = null
)

@Serializable
data class DiscordRemoteMessage(
    val id: String = "",
    @SerialName("channel_id") val channelId: String = "",
    val content: String = "",
    val timestamp: String = "",
    val author: DiscordAuthor = DiscordAuthor(),
    val attachments: List<DiscordRemoteAttachment> = emptyList()
)

@Serializable
private data class DiscordPayload(
    val content: String,
    val username: String? = null
)

class DiscordBridgeService(
    private val httpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    suspend fun verifyWebhook(webhookUrl: String): Result<DiscordWebhookInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = webhookUrl.trim()
            require(cleaned.startsWith("https://discord.com/api/webhooks/") ||
                cleaned.startsWith("https://discordapp.com/api/webhooks/")) {
                "Enter a valid Discord webhook URL (https://discord.com/api/webhooks/...)."
            }
            val request = Request.Builder().url(cleaned).get().build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Discord returned HTTP ${response.code}: ${body.take(180)}")
                }
                json.decodeFromString<DiscordWebhookInfo>(body)
            }
        }
    }

    suspend fun sendWebhookMessage(
        context: Context,
        webhookUrl: String,
        content: String,
        attachments: List<AttachmentItem>
    ): Result<String> = withContext(Dispatchers.IO) {
        retryOnTransientIo {
            val cleaned = webhookUrl.trim()
            require(cleaned.isNotBlank()) { "Discord webhook URL is not configured." }
            val urlWithWait = if (cleaned.contains("?")) "$cleaned&wait=true" else "$cleaned?wait=true"

            val requestBody = buildMultipartOrJson(
                context = context,
                content = content,
                username = "BEAM",
                attachments = attachments
            )

            val request = Request.Builder()
                .url(urlWithWait)
                .post(requestBody)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Discord webhook HTTP ${response.code}: ${respBody.take(180)}")
                }
                val parsed = runCatching { json.decodeFromString<DiscordRemoteMessage>(respBody) }.getOrNull()
                parsed?.id?.ifBlank { null } ?: "discord-webhook-${System.currentTimeMillis()}"
            }
        }
    }

    suspend fun sendBotMessage(
        context: Context,
        botToken: String,
        channelId: String,
        content: String,
        attachments: List<AttachmentItem>
    ): Result<String> = withContext(Dispatchers.IO) {
        retryOnTransientIo {
            val token = botToken.trim().removePrefix("Bot ")
            val channel = channelId.trim()
            require(token.isNotBlank() && channel.isNotBlank()) {
                "Discord Bot Token and Channel ID are required."
            }
            val url = "https://discord.com/api/v10/channels/$channel/messages"
            val requestBody = buildMultipartOrJson(
                context = context,
                content = content,
                username = null,
                attachments = attachments
            )

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bot $token")
                .post(requestBody)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Discord Bot API HTTP ${response.code}: ${respBody.take(180)}")
                }
                val parsed = runCatching { json.decodeFromString<DiscordRemoteMessage>(respBody) }.getOrNull()
                parsed?.id?.ifBlank { null } ?: "discord-bot-${System.currentTimeMillis()}"
            }
        }
    }

    private suspend fun <T> retryOnTransientIo(block: () -> T): Result<T> {
        val first = runCatching(block)
        val err = first.exceptionOrNull()
        if (err is java.io.IOException) {
            kotlinx.coroutines.delay(350L)
            return runCatching(block)
        }
        return first
    }

    suspend fun fetchChannelMessages(
        botToken: String,
        channelId: String,
        limit: Int = 25
    ): Result<List<DiscordRemoteMessage>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = botToken.trim().removePrefix("Bot ")
            val channel = channelId.trim()
            require(token.isNotBlank() && channel.isNotBlank()) {
                "Discord Bot Token and Channel ID are required to sync channel messages."
            }
            val url = "https://discord.com/api/v10/channels/$channel/messages?limit=$limit"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bot $token")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Discord sync HTTP ${response.code}: ${respBody.take(180)}")
                }
                json.decodeFromString<List<DiscordRemoteMessage>>(respBody).reversed()
            }
        }
    }

    private fun buildMultipartOrJson(
        context: Context,
        content: String,
        username: String?,
        attachments: List<AttachmentItem>
    ): okhttp3.RequestBody {
        val payloadJson = json.encodeToString(
            DiscordPayload.serializer(),
            DiscordPayload(content = content, username = username)
        )
        if (attachments.isEmpty()) {
            return payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType())
        }

        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("payload_json", payloadJson)

        attachments.forEachIndexed { index, item ->
            val bytes = readUriBytes(context, Uri.parse(item.uriString))
            if (bytes != null) {
                val mediaType = runCatching { item.mimeType.toMediaType() }
                    .getOrDefault("application/octet-stream".toMediaType())
                multipart.addFormDataPart(
                    name = "files[$index]",
                    filename = item.displayName.ifBlank { "beam_file_$index" },
                    body = bytes.toRequestBody(mediaType)
                )
            }
        }
        return multipart.build()
    }

    private fun readUriBytes(context: Context, uri: Uri, maxBytes: Int = 8 * 1024 * 1024): ByteArray? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    if (total + read > maxBytes) {
                        error("Attachment exceeds 8 MB Discord upload limit.")
                    }
                    out.write(buffer, 0, read)
                    total += read
                }
                out.toByteArray()
            }
        }.getOrNull()
    }
}
