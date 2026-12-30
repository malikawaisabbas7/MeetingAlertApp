package com.meetingalert.app.data.local

import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.meetingalert.app.data.local.database.MeetingAlertDatabase
import com.meetingalert.app.data.local.entity.DeviceEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val testDbName = "migration_v1_v2_test.db"
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        context.deleteDatabase(testDbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(testDbName)
    }

    @Test
    fun migrate1To2_preservesExistingDataAndForeignKeysAndSupportsDevices() {
        // 1. Create a real SQLite v1 database using the exact schema from 1.json
        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `user_profiles` (`userId` TEXT NOT NULL, `fullName` TEXT NOT NULL, `preferredName` TEXT NOT NULL, `aliases` TEXT NOT NULL, `rollNumber` TEXT NOT NULL, `employeeId` TEXT NOT NULL, `email` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`userId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `meeting_profiles` (`profileId` TEXT NOT NULL, `userId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `meetingTopic` TEXT NOT NULL, `participantName` TEXT NOT NULL, `aliases` TEXT NOT NULL, `identifier` TEXT NOT NULL, `expectedContribution` TEXT NOT NULL, `defaultPriority` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`profileId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_profiles_userId` ON `meeting_profiles` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_profiles_userId_isActive` ON `meeting_profiles` (`userId`, `isActive`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `keywords` (`keywordId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `value` TEXT NOT NULL, `category` TEXT NOT NULL, `matchingMode` TEXT NOT NULL, `priority` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`keywordId`), FOREIGN KEY(`profileId`) REFERENCES `meeting_profiles`(`profileId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_keywords_profileId` ON `keywords` (`profileId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `meeting_sessions` (`sessionId` TEXT NOT NULL, `userId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `profileName` TEXT NOT NULL, `meetingTitle` TEXT NOT NULL, `platform` TEXT NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `endedAtEpochMs` INTEGER, `monitoringHealth` TEXT NOT NULL, `mentionCount` INTEGER NOT NULL, `acknowledgedCount` INTEGER NOT NULL, `resolvedCount` INTEGER NOT NULL, PRIMARY KEY(`sessionId`))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_sessions_userId` ON `meeting_sessions` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_sessions_profileId` ON `meeting_sessions` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_sessions_startedAtEpochMs` ON `meeting_sessions` (`startedAtEpochMs`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `mention_events` (`eventId` TEXT NOT NULL, `userId` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `platform` TEXT NOT NULL, `matchedKeyword` TEXT NOT NULL, `category` TEXT NOT NULL, `priority` TEXT NOT NULL, `confidenceScore` INTEGER NOT NULL, `captionContext` TEXT, `detectedAtEpochMs` INTEGER NOT NULL, `status` TEXT NOT NULL, `acknowledgedAtEpochMs` INTEGER, `resolvedAtEpochMs` INTEGER, `snoozedUntilEpochMs` INTEGER, `repetitionCount` INTEGER NOT NULL, `source` TEXT NOT NULL, `schemaVersion` INTEGER NOT NULL, PRIMARY KEY(`eventId`), FOREIGN KEY(`sessionId`) REFERENCES `meeting_sessions`(`sessionId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_userId` ON `mention_events` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_sessionId` ON `mention_events` (`sessionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_profileId` ON `mention_events` (`profileId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_status` ON `mention_events` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_detectedAtEpochMs` ON `mention_events` (`detectedAtEpochMs`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `alert_settings` (`userId` TEXT NOT NULL, `soundEnabled` INTEGER NOT NULL, `vibrationEnabled` INTEGER NOT NULL, `repeatIntervalSeconds` INTEGER NOT NULL, `maxRepetitions` INTEGER NOT NULL, `escalationEnabled` INTEGER NOT NULL, `quietHoursEnabled` INTEGER NOT NULL, `quietHoursStartMinutes` INTEGER NOT NULL, `quietHoursEndMinutes` INTEGER NOT NULL, `retainCaptionContext` INTEGER NOT NULL, `dataRetentionDays` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`userId`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `pending_sync` (`syncId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `operation` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `lastAttemptAtEpochMs` INTEGER, `createdAtEpochMs` INTEGER NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_sync_entityType_entityId` ON `pending_sync` (`entityType`, `entityId`)")

                db.execSQL("INSERT INTO user_profiles VALUES ('u1', 'Awais Abbas', 'Awais', '[]', '12345', '', 'awais@test.com', 1000)")
                db.execSQL("INSERT INTO meeting_profiles VALUES ('p1', 'u1', 'Uni', '', 'Android', 'Awais', '[]', '12345', '', 'HIGH', 1, 1, 1000, 1000)")
                db.execSQL("INSERT INTO keywords VALUES ('k1', 'p1', 'Android', 'TOPIC', 'CASE_INSENSITIVE', 'HIGH', 1, 1000)")
                db.execSQL("INSERT INTO meeting_sessions VALUES ('s1', 'u1', 'p1', 'Uni', 'Presentation', 'GOOGLE_MEET', 1000, NULL, 'EXTENSION_NOT_INSTALLED', 1, 0, 0)")
                db.execSQL("INSERT INTO mention_events VALUES ('e1', 'u1', 's1', 'p1', 'GOOGLE_MEET', 'Android', 'DIRECT_REQUEST', 'HIGH', 95, 'Awais Android', 1000, 'ALERTING', NULL, NULL, NULL, 0, 'ANDROID_SIMULATOR', 1)")
                db.execSQL("INSERT INTO pending_sync VALUES (1, 'u1', 'USER_PROFILE', 'u1', 'UPSERT', '{}', 0, NULL, 1000)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(testDbName)
                .callback(callback)
                .build()
        )
        v1Helper.writableDatabase.close()
        v1Helper.close()

        // 2. Open with Room v3 + MIGRATION_1_2 + MIGRATION_2_3 (Room validates every table, column, index, and FK)
        val migratedDb = Room.databaseBuilder(
            context,
            MeetingAlertDatabase::class.java,
            testDbName
        ).addMigrations(
            MeetingAlertDatabase.MIGRATION_1_2,
            MeetingAlertDatabase.MIGRATION_2_3
        ).build()

        runBlocking {
            val profile = migratedDb.meetingProfileDao().getById("p1")
            assertNotNull(profile)
            assertEquals("Uni", profile?.name)

            // Verify @Upsert on parent preserves child keywords
            migratedDb.meetingProfileDao().upsert(profile!!.copy(name = "Uni Updated"))
            val keywords = migratedDb.keywordDao().getByProfile("p1")
            assertEquals(1, keywords.size)
            assertEquals(0L, keywords.first().updatedAtEpochMs)

            // Verify mention event preserved along with v3 defaults
            val event = migratedDb.mentionEventDao().getById("e1")
            assertNotNull(event)
            assertEquals("Android", event?.matchedKeyword)
            assertEquals(0L, event?.syncRevision)
            assertEquals(0L, event?.serverUpdatedAtEpochMs)
            assertEquals(false, event?.isDeleted)
            assertEquals(null, event?.deletedAtEpochMs)

            // Verify pending_sync preserved with default PENDING status
            val pending = migratedDb.pendingSyncDao().getPendingForUser("u1")
            assertEquals(1, pending.size)
            assertEquals("PENDING", pending.first().syncStatus)

            // Verify new DeviceEntity table works
            migratedDb.deviceDao().upsert(
                DeviceEntity("d1", "u1", "TECNO LD7", "ANDROID", "tok_1", 2000L, true, true)
            )
            val devices = migratedDb.deviceDao().observeByUserId("u1").first()
            assertEquals(1, devices.size)
            assertEquals("TECNO LD7", devices.first().deviceName)
        }
        migratedDb.close()
    }

    @Test
    fun migrate2To3_preservesRecordsAndAppliesRevisionAndTombstoneDefaults() {
        val v2DbName = "migration_v2_v3_test.db"
        context.deleteDatabase(v2DbName)
        try {
            val callback = object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `user_profiles` (`userId` TEXT NOT NULL, `fullName` TEXT NOT NULL, `preferredName` TEXT NOT NULL, `aliases` TEXT NOT NULL, `rollNumber` TEXT NOT NULL, `employeeId` TEXT NOT NULL, `email` TEXT NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`userId`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `meeting_profiles` (`profileId` TEXT NOT NULL, `userId` TEXT NOT NULL, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `meetingTopic` TEXT NOT NULL, `participantName` TEXT NOT NULL, `aliases` TEXT NOT NULL, `identifier` TEXT NOT NULL, `expectedContribution` TEXT NOT NULL, `defaultPriority` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`profileId`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_profiles_userId` ON `meeting_profiles` (`userId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_profiles_userId_isActive` ON `meeting_profiles` (`userId`, `isActive`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `keywords` (`keywordId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `value` TEXT NOT NULL, `category` TEXT NOT NULL, `matchingMode` TEXT NOT NULL, `priority` TEXT NOT NULL, `isEnabled` INTEGER NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`keywordId`), FOREIGN KEY(`profileId`) REFERENCES `meeting_profiles`(`profileId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_keywords_profileId` ON `keywords` (`profileId`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `meeting_sessions` (`sessionId` TEXT NOT NULL, `userId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `profileName` TEXT NOT NULL, `meetingTitle` TEXT NOT NULL, `platform` TEXT NOT NULL, `startedAtEpochMs` INTEGER NOT NULL, `endedAtEpochMs` INTEGER, `monitoringHealth` TEXT NOT NULL, `mentionCount` INTEGER NOT NULL, `acknowledgedCount` INTEGER NOT NULL, `resolvedCount` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`sessionId`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_sessions_userId` ON `meeting_sessions` (`userId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_sessions_profileId` ON `meeting_sessions` (`profileId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_meeting_sessions_startedAtEpochMs` ON `meeting_sessions` (`startedAtEpochMs`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `mention_events` (`eventId` TEXT NOT NULL, `userId` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `profileId` TEXT NOT NULL, `platform` TEXT NOT NULL, `matchedKeyword` TEXT NOT NULL, `category` TEXT NOT NULL, `priority` TEXT NOT NULL, `confidenceScore` INTEGER NOT NULL, `captionContext` TEXT, `detectedAtEpochMs` INTEGER NOT NULL, `status` TEXT NOT NULL, `acknowledgedAtEpochMs` INTEGER, `resolvedAtEpochMs` INTEGER, `snoozedUntilEpochMs` INTEGER, `repetitionCount` INTEGER NOT NULL, `source` TEXT NOT NULL, `schemaVersion` INTEGER NOT NULL, PRIMARY KEY(`eventId`), FOREIGN KEY(`sessionId`) REFERENCES `meeting_sessions`(`sessionId`) ON UPDATE NO ACTION ON DELETE CASCADE )")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_userId` ON `mention_events` (`userId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_sessionId` ON `mention_events` (`sessionId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_profileId` ON `mention_events` (`profileId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_status` ON `mention_events` (`status`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_mention_events_detectedAtEpochMs` ON `mention_events` (`detectedAtEpochMs`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `alert_settings` (`userId` TEXT NOT NULL, `soundEnabled` INTEGER NOT NULL, `vibrationEnabled` INTEGER NOT NULL, `repeatIntervalSeconds` INTEGER NOT NULL, `maxRepetitions` INTEGER NOT NULL, `escalationEnabled` INTEGER NOT NULL, `quietHoursEnabled` INTEGER NOT NULL, `quietHoursStartMinutes` INTEGER NOT NULL, `quietHoursEndMinutes` INTEGER NOT NULL, `retainCaptionContext` INTEGER NOT NULL, `dataRetentionDays` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`userId`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `devices` (`deviceId` TEXT NOT NULL, `userId` TEXT NOT NULL, `deviceName` TEXT NOT NULL, `deviceType` TEXT NOT NULL, `fcmToken` TEXT, `lastActiveEpochMs` INTEGER NOT NULL, `isCurrentDevice` INTEGER NOT NULL, `isActiveSession` INTEGER NOT NULL, PRIMARY KEY(`deviceId`))")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_devices_userId` ON `devices` (`userId`)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `pending_sync` (`syncId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `userId` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `operation` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `retryCount` INTEGER NOT NULL, `lastAttemptAtEpochMs` INTEGER, `createdAtEpochMs` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL DEFAULT 'PENDING', `lastErrorCode` TEXT, `lastErrorMessage` TEXT)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_sync_entityType_entityId` ON `pending_sync` (`entityType`, `entityId`)")
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_pending_sync_userId_syncStatus` ON `pending_sync` (`userId`, `syncStatus`)")

                    db.execSQL("INSERT INTO user_profiles VALUES ('u2', 'Sara Khan', 'Sara', '[]', '54321', '', 'sara@test.com', 2000)")
                    db.execSQL("INSERT INTO meeting_profiles VALUES ('p2', 'u2', 'Standup', '', 'Sprint', 'Sara', '[]', '54321', '', 'MEDIUM', 1, 1, 2000, 2000)")
                    db.execSQL("INSERT INTO keywords VALUES ('k2', 'p2', 'Sprint', 'TOPIC', 'CASE_INSENSITIVE', 'MEDIUM', 1, 2000, 2000)")
                    db.execSQL("INSERT INTO meeting_sessions VALUES ('s2', 'u2', 'p2', 'Standup', 'Daily Sync', 'GOOGLE_MEET', 2000, NULL, 'EXTENSION_NOT_INSTALLED', 1, 0, 0, 2000)")
                    db.execSQL("INSERT INTO mention_events VALUES ('e2', 'u2', 's2', 'p2', 'GOOGLE_MEET', 'Sprint', 'TOPIC_DISCUSSION', 'MEDIUM', 88, 'Sprint planning', 2000, 'ALERTING', NULL, NULL, NULL, 0, 'ANDROID_SIMULATOR', 1)")
                    db.execSQL("INSERT INTO alert_settings VALUES ('u2', 1, 1, 30, 5, 1, 0, 1320, 420, 1, 30, 2000)")
                    db.execSQL("INSERT INTO devices VALUES ('d2', 'u2', 'TECNO LD7', 'ANDROID', 'tok_2', 2000, 1, 1)")
                    db.execSQL("INSERT INTO pending_sync VALUES (1, 'u2', 'USER_PROFILE', 'u2', 'UPSERT', '{}', 1, 2100, 2000, 'RETRY_PENDING', 'NET', 'timeout')")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }

            val v2Helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(v2DbName)
                    .callback(callback)
                    .build()
            )
            v2Helper.writableDatabase.close()
            v2Helper.close()

            val migratedDb = Room.databaseBuilder(
                context,
                MeetingAlertDatabase::class.java,
                v2DbName
            ).addMigrations(MeetingAlertDatabase.MIGRATION_2_3).build()

            runBlocking {
                val user = migratedDb.userProfileDao().getByUserId("u2")
                assertNotNull(user)
                assertEquals("Sara Khan", user?.fullName)
                assertEquals(0L, user?.syncRevision)
                assertEquals(0L, user?.serverUpdatedAtEpochMs)

                val profile = migratedDb.meetingProfileDao().getById("p2")
                assertNotNull(profile)
                assertEquals(0L, profile?.syncRevision)
                assertEquals(false, profile?.isDeleted)
                assertEquals(null, profile?.deletedAtEpochMs)

                val keywords = migratedDb.keywordDao().getByProfile("p2")
                assertEquals(1, keywords.size)
                assertEquals(0L, keywords.first().syncRevision)
                assertEquals(false, keywords.first().isDeleted)

                val session = migratedDb.meetingSessionDao().getById("s2")
                assertNotNull(session)
                assertEquals(0L, session?.syncRevision)
                assertEquals(false, session?.isDeleted)

                val event = migratedDb.mentionEventDao().getById("e2")
                assertNotNull(event)
                assertEquals(0L, event?.syncRevision)
                assertEquals(0L, event?.serverUpdatedAtEpochMs)
                assertEquals(false, event?.isDeleted)
                assertEquals(null, event?.deletedAtEpochMs)

                val settings = migratedDb.alertSettingsDao().getByUserId("u2")
                assertNotNull(settings)
                assertEquals(0L, settings?.syncRevision)
                assertEquals(0L, settings?.serverUpdatedAtEpochMs)

                val devices = migratedDb.deviceDao().observeByUserId("u2").first()
                assertEquals(1, devices.size)
                assertEquals(0L, devices.first().syncRevision)
                assertEquals(false, devices.first().isDeleted)

                // Verify tombstone update hides row from active DAO query while preserving row & FK in SQLite
                migratedDb.keywordDao().upsert(
                    keywords.first().copy(isDeleted = true, deletedAtEpochMs = 5000L, syncRevision = 2L)
                )
                assertEquals(null, migratedDb.keywordDao().getById("k2"))
                migratedDb.openHelper.readableDatabase.query(
                    "SELECT isDeleted, deletedAtEpochMs, syncRevision FROM keywords WHERE keywordId = 'k2'"
                ).use { cursor ->
                    assertEquals(true, cursor.moveToFirst())
                    assertEquals(1, cursor.getInt(0))
                    assertEquals(5000L, cursor.getLong(1))
                    assertEquals(2L, cursor.getLong(2))
                }
                assertNotNull(migratedDb.meetingProfileDao().getById("p2"))
            }
            migratedDb.close()
        } finally {
            context.deleteDatabase(v2DbName)
        }
    }
}
