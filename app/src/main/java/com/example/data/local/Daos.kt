package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.model.ChannelType
import com.example.model.MessageDeliveryStatus
import com.example.model.ScheduledBeamStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, lastMessageTimestamp DESC")
    fun observeAllConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    fun observeConversation(conversationId: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :conversationId LIMIT 1")
    suspend fun getConversationById(conversationId: String): ConversationEntity?

    @Query("SELECT * FROM conversations")
    suspend fun getAllConversationsOnce(): List<ConversationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Query(
        "UPDATE conversations SET lastMessagePreview = :preview, lastMessageTimestamp = :timestamp WHERE id = :conversationId"
    )
    suspend fun updateLastMessage(conversationId: String, preview: String, timestamp: Long)

    @Query(
        "UPDATE conversations SET lastMessagePreview = :preview, lastMessageTimestamp = :timestamp, unreadCount = unreadCount + 1 WHERE id = :conversationId"
    )
    suspend fun updateIncomingLastMessage(conversationId: String, preview: String, timestamp: Long)

    @Query("UPDATE conversations SET channelType = :channelType WHERE id = :conversationId")
    suspend fun updateChannelType(conversationId: String, channelType: ChannelType)

    @Query("UPDATE conversations SET subject = :subject WHERE id = :conversationId")
    suspend fun updateSubject(conversationId: String, subject: String)

    @Query("UPDATE conversations SET recipientsJson = :recipientsJson, isGroup = :isGroup WHERE id = :conversationId")
    suspend fun updateRecipients(conversationId: String, recipientsJson: String, isGroup: Boolean)

    @Query("UPDATE conversations SET title = :title, recipientsJson = :recipientsJson, isGroup = :isGroup WHERE id = :conversationId")
    suspend fun updateTitleAndRecipients(conversationId: String, title: String, recipientsJson: String, isGroup: Boolean)

    @Query("UPDATE conversations SET isPinned = :pinned WHERE id = :conversationId")
    suspend fun setPinned(conversationId: String, pinned: Boolean)

    @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :conversationId")
    suspend fun markAsRead(conversationId: String)

    @Query("DELETE FROM conversations WHERE id = :conversationId")
    suspend fun deleteConversation(conversationId: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC")
    fun observeMessagesForConversation(conversationId: String): Flow<List<MessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Query("SELECT * FROM messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Query("UPDATE messages SET status = :status, statusDetail = :statusDetail WHERE id = :messageId")
    suspend fun updateMessageStatus(
        messageId: String,
        status: MessageDeliveryStatus,
        statusDetail: String = ""
    )

    @Query(
        "UPDATE messages SET body = :body, attachmentsJson = :attachmentsJson, status = :status, statusDetail = :statusDetail WHERE id = :messageId"
    )
    suspend fun updateMessageContentAndAttachments(
        messageId: String,
        body: String,
        attachmentsJson: String,
        status: MessageDeliveryStatus,
        statusDetail: String = ""
    )

    @Query("UPDATE messages SET senderName = :senderName WHERE conversationId = :conversationId AND isFromMe = 0")
    suspend fun updateIncomingSenderName(conversationId: String, senderName: String)

    @Query("UPDATE messages SET reactionsJson = :reactionsJson WHERE id = :messageId")
    suspend fun updateMessageReactions(messageId: String, reactionsJson: String)

    @Query("UPDATE messages SET conversationId = :newConversationId WHERE id = :messageId")
    suspend fun moveMessageToConversation(messageId: String, newConversationId: String)

    @Query("SELECT COUNT(*) FROM messages WHERE conversationId = :conversationId")
    suspend fun countMessagesInConversation(conversationId: String): Int

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    @Query("SELECT EXISTS(SELECT 1 FROM messages WHERE externalMessageId = :externalId)")
    suspend fun existsByExternalId(externalId: String): Boolean

    @Query(
        "SELECT EXISTS(SELECT 1 FROM messages WHERE conversationId = :conversationId AND body = :body AND ABS(timestamp - :timestamp) < 4000)"
    )
    suspend fun existsNearDuplicate(conversationId: String, body: String, timestamp: Long): Boolean
}

@Dao
interface ScheduledMessageDao {
    @Query("SELECT * FROM scheduled_messages ORDER BY scheduledAtMillis ASC")
    fun observeAllScheduled(): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE id = :id LIMIT 1")
    suspend fun getScheduledById(id: String): ScheduledMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScheduled(scheduled: ScheduledMessageEntity)

    @Query("UPDATE scheduled_messages SET status = :status, errorMessage = :errorMessage WHERE id = :id")
    suspend fun updateStatus(id: String, status: ScheduledBeamStatus, errorMessage: String? = null)

    @Query("DELETE FROM scheduled_messages WHERE id = :id")
    suspend fun deleteScheduled(id: String)
}

@Dao
interface IntegrationConfigDao {
    @Query("SELECT * FROM integration_configs")
    fun observeAllConfigs(): Flow<List<IntegrationConfigEntity>>

    @Query("SELECT * FROM integration_configs WHERE channelKey = :channelKey LIMIT 1")
    suspend fun getConfig(channelKey: String): IntegrationConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: IntegrationConfigEntity)
}

@Dao
interface ContactLinkDao {
    @Query("SELECT * FROM contact_links")
    suspend fun getAllLinks(): List<ContactLinkEntity>

    @Query("SELECT * FROM contact_links WHERE phoneKey = :phoneKey LIMIT 1")
    suspend fun getByKey(phoneKey: String): ContactLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLink(link: ContactLinkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLinks(links: List<ContactLinkEntity>)
}
