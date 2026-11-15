package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class MessengerPageInfo(
    val id: String = "",
    val name: String = "Messenger Page"
)

@Serializable
data class MessengerParticipant(
    val id: String = "",
    val name: String = "",
    val email: String? = null
)

@Serializable
data class MessengerParticipantsList(
    val data: List<MessengerParticipant> = emptyList()
)

@Serializable
data class MessengerGraphMessage(
    val id: String = "",
    val message: String = "",
    @SerialName("created_time") val createdTime: String = "",
    val from: MessengerParticipant? = null
)

@Serializable
data class MessengerMessagesWrapper(
    val data: List<MessengerGraphMessage> = emptyList()
)

@Serializable
data class MessengerConversationThread(
    val id: String = "",
    val participants: MessengerParticipantsList = MessengerParticipantsList(),
    val messages: MessengerMessagesWrapper = MessengerMessagesWrapper()
)

@Serializable
private data class MessengerConversationsResponse(
    val data: List<MessengerConversationThread> = emptyList()
)

@Serializable
private data class MessengerSendRequest(
    @SerialName("messaging_type") val messagingType: String = "UPDATE",
    val recipient: MessengerRecipient,
    val message: MessengerMessageBody
)

@Serializable
private data class MessengerRecipient(
    val id: String
)

@Serializable
private data class MessengerMessageBody(
    val text: String
)

@Serializable
private data class MessengerSendResponse(
    @SerialName("recipient_id") val recipientId: String = "",
    @SerialName("message_id") val messageId: String = ""
)

class MessengerBridgeService(
    private val httpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun verifyPageToken(pageAccessToken: String): Result<MessengerPageInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val token = pageAccessToken.trim()
                require(token.isNotBlank()) { "Meta Page Access Token is empty." }
                val url = "https://graph.facebook.com/v21.0/me?fields=id,name&access_token=$token"
                val request = Request.Builder().url(url).get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error("Meta Graph API HTTP ${response.code}: ${body.take(180)}")
                    }
                    json.decodeFromString<MessengerPageInfo>(body)
                }
            }
        }

    suspend fun sendGraphMessage(
        pageAccessToken: String,
        recipientPsid: String,
        text: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val attempt: () -> String = {
            val token = pageAccessToken.trim()
            val psid = recipientPsid.trim()
            require(token.isNotBlank() && psid.isNotBlank()) {
                "Page Access Token and Recipient PSID are required."
            }
            val url = "https://graph.facebook.com/v21.0/me/messages?access_token=$token"
            val payload = json.encodeToString(
                MessengerSendRequest.serializer(),
                MessengerSendRequest(
                    recipient = MessengerRecipient(id = psid),
                    message = MessengerMessageBody(text = text)
                )
            )
            val request = Request.Builder()
                .url(url)
                .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Messenger Graph API HTTP ${response.code}: ${body.take(180)}")
                }
                val parsed = runCatching { json.decodeFromString<MessengerSendResponse>(body) }.getOrNull()
                parsed?.messageId?.ifBlank { null } ?: "messenger-${System.currentTimeMillis()}"
            }
        }
        val first = runCatching(attempt)
        if (first.exceptionOrNull() is java.io.IOException) {
            kotlinx.coroutines.delay(350L)
            runCatching(attempt)
        } else {
            first
        }
    }

    suspend fun fetchPageConversations(
        pageAccessToken: String
    ): Result<List<MessengerConversationThread>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = pageAccessToken.trim()
            require(token.isNotBlank()) { "Meta Page Access Token is required to sync Messenger." }
            val url =
                "https://graph.facebook.com/v21.0/me/conversations?fields=id,participants,messages.limit(15){id,message,from,created_time}&access_token=$token"
            val request = Request.Builder().url(url).get().build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Messenger sync HTTP ${response.code}: ${body.take(180)}")
                }
                json.decodeFromString<MessengerConversationsResponse>(body).data
            }
        }
    }
}
