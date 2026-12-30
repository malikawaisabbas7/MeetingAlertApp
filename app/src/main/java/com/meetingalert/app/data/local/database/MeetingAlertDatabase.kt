package com.meetingalert.app.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.meetingalert.app.data.local.dao.AlertSettingsDao
import com.meetingalert.app.data.local.dao.DeviceDao
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.dao.UserProfileDao
import com.meetingalert.app.data.local.entity.AlertSettingsEntity
import com.meetingalert.app.data.local.entity.DeviceEntity
import com.meetingalert.app.data.local.entity.KeywordEntity
import com.meetingalert.app.data.local.entity.MeetingProfileEntity
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.MentionEventEntity
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.local.entity.UserProfileEntity

@Database(
    entities = [
        UserProfileEntity::class,
        MeetingProfileEntity::class,
        KeywordEntity::class,
        MeetingSessionEntity::class,
        MentionEventEntity::class,
        AlertSettingsEntity::class,
        DeviceEntity::class,
        PendingSyncEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class MeetingAlertDatabase : RoomDatabase() {
    abstract fun userProfileDao(): UserProfileDao
    abstract fun meetingProfileDao(): MeetingProfileDao
    abstract fun keywordDao(): KeywordDao
    abstract fun meetingSessionDao(): MeetingSessionDao
    abstract fun mentionEventDao(): MentionEventDao
    abstract fun alertSettingsDao(): AlertSettingsDao
    abstract fun deviceDao(): DeviceDao
    abstract fun pendingSyncDao(): PendingSyncDao

    companion object {
        const val DATABASE_NAME = "meeting_alert.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `devices` (
                        `deviceId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `deviceName` TEXT NOT NULL,
                        `deviceType` TEXT NOT NULL,
                        `fcmToken` TEXT,
                        `lastActiveEpochMs` INTEGER NOT NULL,
                        `isCurrentDevice` INTEGER NOT NULL,
                        `isActiveSession` INTEGER NOT NULL,
                        PRIMARY KEY(`deviceId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_devices_userId` ON `devices` (`userId`)")

                db.execSQL("ALTER TABLE `keywords` ADD COLUMN `updatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_sessions` ADD COLUMN `updatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `pending_sync` ADD COLUMN `syncStatus` TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE `pending_sync` ADD COLUMN `lastErrorCode` TEXT")
                db.execSQL("ALTER TABLE `pending_sync` ADD COLUMN `lastErrorMessage` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_sync_userId_syncStatus` ON `pending_sync` (`userId`, `syncStatus`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_profiles` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `user_profiles` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `meeting_profiles` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_profiles` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_profiles` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_profiles` ADD COLUMN `deletedAtEpochMs` INTEGER")

                db.execSQL("ALTER TABLE `keywords` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `keywords` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `keywords` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `keywords` ADD COLUMN `deletedAtEpochMs` INTEGER")

                db.execSQL("ALTER TABLE `meeting_sessions` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_sessions` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_sessions` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `meeting_sessions` ADD COLUMN `deletedAtEpochMs` INTEGER")

                db.execSQL("ALTER TABLE `mention_events` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `mention_events` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `mention_events` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `mention_events` ADD COLUMN `deletedAtEpochMs` INTEGER")

                db.execSQL("ALTER TABLE `alert_settings` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `alert_settings` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `devices` ADD COLUMN `syncRevision` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `devices` ADD COLUMN `serverUpdatedAtEpochMs` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `devices` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `devices` ADD COLUMN `deletedAtEpochMs` INTEGER")
            }
        }
    }
}
