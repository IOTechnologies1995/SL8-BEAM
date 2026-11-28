package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.ChannelType
import com.example.model.MessageDeliveryStatus
import com.example.model.ScheduledBeamStatus

class BeamTypeConverters {
    @TypeConverter
    fun fromChannelType(value: ChannelType): String = value.name

    @TypeConverter
    fun toChannelType(value: String): ChannelType =
        runCatching { ChannelType.valueOf(value) }.getOrDefault(ChannelType.SMS)

    @TypeConverter
    fun fromMessageStatus(value: MessageDeliveryStatus): String = value.name

    @TypeConverter
    fun toMessageStatus(value: String): MessageDeliveryStatus =
        runCatching { MessageDeliveryStatus.valueOf(value) }.getOrDefault(MessageDeliveryStatus.SENT)

    @TypeConverter
    fun fromScheduledStatus(value: ScheduledBeamStatus): String = value.name

    @TypeConverter
    fun toScheduledStatus(value: String): ScheduledBeamStatus =
        runCatching { ScheduledBeamStatus.valueOf(value) }.getOrDefault(ScheduledBeamStatus.PENDING)
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        ScheduledMessageEntity::class,
        IntegrationConfigEntity::class,
        ContactLinkEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(BeamTypeConverters::class)
abstract class BeamDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun scheduledMessageDao(): ScheduledMessageDao
    abstract fun integrationConfigDao(): IntegrationConfigDao
    abstract fun contactLinkDao(): ContactLinkDao

    companion object {
        @Volatile
        private var INSTANCE: BeamDatabase? = null

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN statusDetail TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS contact_links (phoneKey TEXT NOT NULL PRIMARY KEY, displayName TEXT NOT NULL, rawPhone TEXT NOT NULL, updatedAt INTEGER NOT NULL)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN reactionsJson TEXT NOT NULL DEFAULT '[]'")
            }
        }

        fun getInstance(context: Context): BeamDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BeamDatabase::class.java,
                    "beam_nexus.db"
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
