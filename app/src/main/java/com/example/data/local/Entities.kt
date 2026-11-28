package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.AttachmentItem
import com.example.model.ChannelType
import com.example.model.EmailBridgeConfig
import com.example.model.MessageDeliveryStatus
import com.example.model.MessageReaction
import com.example.model.RecipientInfo
import com.example.model.ScheduledBeamStatus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object BeamJson {
    val codec = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeRecipients(list: List<RecipientInfo>): String = codec.encodeToString(list)
    fun decodeRecipients(raw: String): List<RecipientInfo> = runCatching {
        codec.decodeFromString<List<RecipientInfo>>(raw)
    }.getOrDefault(emptyList())

    fun encodeAttachments(list: List<AttachmentItem>): String = codec.encodeToString(list)
    fun decodeAttachments(raw: String): List<AttachmentItem> = runCatching {
        codec.decodeFromString<List<AttachmentItem>>(raw)
    }.getOrDefault(emptyList())

    fun encodeReactions(list: List<MessageReaction>): String = codec.encodeToString(list)
    fun decodeReactions(raw: String): List<MessageReaction> = runCatching {
        if (raw.isBlank()) emptyList() else codec.decodeFromString<List<MessageReaction>>(raw)
    }.getOrDefault(emptyList())

    fun encodeEmailConfig(cfg: EmailBridgeConfig): String = codec.encodeToString(cfg)
    fun decodeEmailConfig(raw: String): EmailBridgeConfig? = runCatching {
        if (raw.isBlank()) null else codec.decodeFromString<EmailBridgeConfig>(raw)
    }.getOrNull()
}

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val isGroup: Boolean,
    val channelType: ChannelType,
    val recipientsJson: String,
    val externalTargetId: String = "",
    val subject: String = "",
    val lastMessagePreview: String = "",
    val lastMessageTimestamp: Long = System.currentTimeMillis(),
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val rcsCapabilitiesActive: Boolean = false
) {
    val recipients: List<RecipientInfo>
        get() = BeamJson.decodeRecipients(recipientsJson)
}

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId"), Index("externalMessageId")]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderName: String,
    val isFromMe: Boolean,
    val subject: String = "",
    val body: String,
    val channelType: ChannelType,
    val attachmentsJson: String = "[]",
    val timestamp: Long = System.currentTimeMillis(),
    val status: MessageDeliveryStatus = MessageDeliveryStatus.SENT,
    val statusDetail: String = "",
    val externalMessageId: String? = null,
    val reactionsJson: String = "[]"
) {
    val attachments: List<AttachmentItem>
        get() = BeamJson.decodeAttachments(attachmentsJson)

    val reactions: List<MessageReaction>
        get() = BeamJson.decodeReactions(reactionsJson)
}

@Entity(
    tableName = "scheduled_messages",
    indices = [Index("conversationId"), Index("scheduledAtMillis")]
)
data class ScheduledMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val conversationTitle: String,
    val channelType: ChannelType,
    val recipientsJson: String,
    val externalTargetId: String = "",
    val subject: String = "",
    val body: String,
    val attachmentsJson: String = "[]",
    val scheduledAtMillis: Long,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val status: ScheduledBeamStatus = ScheduledBeamStatus.PENDING,
    val workRequestId: String? = null,
    val errorMessage: String? = null
) {
    val recipients: List<RecipientInfo>
        get() = BeamJson.decodeRecipients(recipientsJson)

    val attachments: List<AttachmentItem>
        get() = BeamJson.decodeAttachments(attachmentsJson)
}

@Entity(tableName = "integration_configs")
data class IntegrationConfigEntity(
    @PrimaryKey val channelKey: String,
    val isEnabled: Boolean = false,
    val primarySecretOrUrl: String = "",
    val secondarySecret: String = "",
    val targetChannelId: String = "",
    val displayName: String = "",
    val extraConfigJson: String = "",
    val lastStatusText: String = "Not configured",
    val lastVerifiedAt: Long? = null
)

@Entity(tableName = "contact_links")
data class ContactLinkEntity(
    @PrimaryKey val phoneKey: String,
    val displayName: String,
    val rawPhone: String,
    val updatedAt: Long = System.currentTimeMillis()
)
