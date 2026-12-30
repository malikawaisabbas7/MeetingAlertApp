package com.meetingalert.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.meetingalert.app.data.local.entity.AlertSettingsEntity
import com.meetingalert.app.data.local.entity.DeviceEntity
import com.meetingalert.app.data.local.entity.KeywordEntity
import com.meetingalert.app.data.local.entity.MeetingProfileEntity
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.MentionEventEntity
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.local.entity.UserProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserProfileDao {
    @Query("SELECT * FROM user_profiles WHERE userId = :userId")
    fun observeByUserId(userId: String): Flow<UserProfileEntity?>

    @Query("SELECT * FROM user_profiles WHERE userId = :userId")
    suspend fun getByUserId(userId: String): UserProfileEntity?

    @Upsert
    suspend fun upsert(entity: UserProfileEntity)

    @Query("DELETE FROM user_profiles WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)
}

@Dao
interface MeetingProfileDao {
    @Query("SELECT * FROM meeting_profiles WHERE userId = :userId AND isDeleted = 0 ORDER BY updatedAtEpochMs DESC")
    fun observeByUserId(userId: String): Flow<List<MeetingProfileEntity>>

    @Query("SELECT * FROM meeting_profiles WHERE userId = :userId AND isDeleted = 0")
    suspend fun getByUserId(userId: String): List<MeetingProfileEntity>

    @Query("SELECT * FROM meeting_profiles WHERE userId = :userId AND isActive = 1 AND isDeleted = 0 LIMIT 1")
    fun observeActive(userId: String): Flow<MeetingProfileEntity?>

    @Query("SELECT * FROM meeting_profiles WHERE profileId = :profileId AND isDeleted = 0")
    fun observeById(profileId: String): Flow<MeetingProfileEntity?>

    @Query("SELECT * FROM meeting_profiles WHERE profileId = :profileId")
    suspend fun getByIdIncludingDeleted(profileId: String): MeetingProfileEntity?

    @Query("SELECT * FROM meeting_profiles WHERE profileId = :profileId AND isDeleted = 0")
    suspend fun getById(profileId: String): MeetingProfileEntity?

    @Upsert
    suspend fun upsert(entity: MeetingProfileEntity)

    @Query("UPDATE meeting_profiles SET isDeleted = 1, isActive = 0, isEnabled = 0, deletedAtEpochMs = :now, updatedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE profileId = :profileId")
    suspend fun softDeleteById(profileId: String, now: Long)

    @Query("DELETE FROM meeting_profiles WHERE profileId = :profileId")
    suspend fun deleteById(profileId: String)

    @Query("DELETE FROM meeting_profiles WHERE isDeleted = 1 AND deletedAtEpochMs < :cutoffEpochMs")
    suspend fun purgeTombstonesOlderThan(cutoffEpochMs: Long): Int

    @Query("UPDATE meeting_profiles SET isActive = 0, updatedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE userId = :userId AND isActive = 1")
    suspend fun clearActive(userId: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE meeting_profiles SET isActive = 1, isEnabled = 1, updatedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE profileId = :profileId")
    suspend fun markActive(profileId: String, now: Long)

    @Transaction
    suspend fun setActiveProfile(userId: String, profileId: String, now: Long) {
        clearActive(userId, now)
        markActive(profileId, now)
    }

    @Query("UPDATE meeting_profiles SET isEnabled = :enabled, updatedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE profileId = :profileId")
    suspend fun setEnabled(profileId: String, enabled: Boolean, now: Long)

    @Query("DELETE FROM meeting_profiles WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)
}

@Dao
interface KeywordDao {
    @Query("SELECT * FROM keywords WHERE profileId = :profileId AND isDeleted = 0 ORDER BY createdAtEpochMs DESC")
    fun observeByProfile(profileId: String): Flow<List<KeywordEntity>>

    @Query("SELECT * FROM keywords WHERE keywordId = :keywordId AND isDeleted = 0")
    suspend fun getById(keywordId: String): KeywordEntity?

    @Query("SELECT * FROM keywords WHERE keywordId = :keywordId")
    suspend fun getByIdIncludingDeleted(keywordId: String): KeywordEntity?

    @Query("SELECT * FROM keywords WHERE profileId = :profileId AND isDeleted = 0")
    suspend fun getByProfile(profileId: String): List<KeywordEntity>

    @Upsert
    suspend fun upsert(entity: KeywordEntity)

    @Upsert
    suspend fun upsertAll(entities: List<KeywordEntity>)

    @Query("UPDATE keywords SET isDeleted = 1, isEnabled = 0, deletedAtEpochMs = :now, updatedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE keywordId = :keywordId")
    suspend fun softDeleteById(keywordId: String, now: Long)

    @Query("DELETE FROM keywords WHERE keywordId = :keywordId")
    suspend fun deleteById(keywordId: String)

    @Query("DELETE FROM keywords WHERE isDeleted = 1 AND deletedAtEpochMs < :cutoffEpochMs")
    suspend fun purgeTombstonesOlderThan(cutoffEpochMs: Long): Int

    @Query("UPDATE keywords SET isEnabled = :enabled, updatedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE keywordId = :keywordId")
    suspend fun setEnabled(keywordId: String, enabled: Boolean, now: Long)
}

@Dao
interface MeetingSessionDao {
    @Query("SELECT * FROM meeting_sessions WHERE userId = :userId AND isDeleted = 0 ORDER BY startedAtEpochMs DESC")
    fun observeByUserId(userId: String): Flow<List<MeetingSessionEntity>>

    @Query("SELECT * FROM meeting_sessions WHERE sessionId = :sessionId AND isDeleted = 0")
    fun observeById(sessionId: String): Flow<MeetingSessionEntity?>

    @Query("SELECT * FROM meeting_sessions WHERE sessionId = :sessionId AND isDeleted = 0")
    suspend fun getById(sessionId: String): MeetingSessionEntity?

    @Query("SELECT * FROM meeting_sessions WHERE sessionId = :sessionId")
    suspend fun getByIdIncludingDeleted(sessionId: String): MeetingSessionEntity?

    @Upsert
    suspend fun upsert(entity: MeetingSessionEntity)

    @Transaction
    suspend fun upsertPreservingCounts(entity: MeetingSessionEntity): MeetingSessionEntity {
        val existing = getByIdIncludingDeleted(entity.sessionId)
        val merged = if (existing != null && !existing.isDeleted) {
            entity.copy(
                startedAtEpochMs = existing.startedAtEpochMs,
                mentionCount = existing.mentionCount,
                acknowledgedCount = existing.acknowledgedCount,
                resolvedCount = existing.resolvedCount,
                syncRevision = existing.syncRevision + 1L,
                serverUpdatedAtEpochMs = existing.serverUpdatedAtEpochMs,
                isDeleted = false,
                deletedAtEpochMs = null
            )
        } else {
            entity
        }
        upsert(merged)
        return merged
    }

    @Query(
        """
        UPDATE meeting_sessions
        SET mentionCount = (
                SELECT COUNT(*) FROM mention_events
                WHERE sessionId = :sessionId AND isDeleted = 0
            ),
            acknowledgedCount = (
                SELECT COUNT(*) FROM mention_events
                WHERE sessionId = :sessionId AND isDeleted = 0 AND acknowledgedAtEpochMs IS NOT NULL
            ),
            resolvedCount = (
                SELECT COUNT(*) FROM mention_events
                WHERE sessionId = :sessionId AND isDeleted = 0 AND resolvedAtEpochMs IS NOT NULL
            ),
            updatedAtEpochMs = :now,
            syncRevision = syncRevision + 1
        WHERE sessionId = :sessionId AND isDeleted = 0
        """
    )
    suspend fun recomputeCounts(sessionId: String, now: Long)

    @Query("DELETE FROM meeting_sessions WHERE startedAtEpochMs < :cutoffEpochMs")
    suspend fun deleteOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM meeting_sessions WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)
}

@Dao
interface MentionEventDao {
    @Query("SELECT * FROM mention_events WHERE userId = :userId AND isDeleted = 0 ORDER BY detectedAtEpochMs DESC")
    fun observeByUserId(userId: String): Flow<List<MentionEventEntity>>

    @Query("SELECT * FROM mention_events WHERE sessionId = :sessionId AND isDeleted = 0 ORDER BY detectedAtEpochMs DESC")
    fun observeBySession(sessionId: String): Flow<List<MentionEventEntity>>

    @Query("SELECT COUNT(*) FROM mention_events WHERE userId = :userId AND isDeleted = 0 AND status IN ('DETECTED', 'ALERTING', 'SNOOZED')")
    fun observeUnacknowledgedCount(userId: String): Flow<Int>

    @Query("SELECT * FROM mention_events WHERE eventId = :eventId AND isDeleted = 0")
    suspend fun getById(eventId: String): MentionEventEntity?

    @Query("SELECT * FROM mention_events WHERE eventId = :eventId")
    suspend fun getByIdIncludingDeleted(eventId: String): MentionEventEntity?

    @Upsert
    suspend fun upsert(entity: MentionEventEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: MentionEventEntity): Long

    @Query(
        """
        UPDATE meeting_sessions
        SET mentionCount = (
                SELECT COUNT(*) FROM mention_events
                WHERE sessionId = :sessionId AND isDeleted = 0
            ),
            acknowledgedCount = (
                SELECT COUNT(*) FROM mention_events
                WHERE sessionId = :sessionId AND isDeleted = 0 AND acknowledgedAtEpochMs IS NOT NULL
            ),
            resolvedCount = (
                SELECT COUNT(*) FROM mention_events
                WHERE sessionId = :sessionId AND isDeleted = 0 AND resolvedAtEpochMs IS NOT NULL
            ),
            updatedAtEpochMs = :now,
            syncRevision = syncRevision + 1
        WHERE sessionId = :sessionId AND isDeleted = 0
        """
    )
    suspend fun recomputeSessionCounts(sessionId: String, now: Long)

    @Transaction
    suspend fun insertEventAndRecomputeSession(entity: MentionEventEntity, now: Long): Boolean {
        val rowId = insertIfAbsent(entity)
        if (rowId == -1L) return false
        recomputeSessionCounts(entity.sessionId, now)
        return true
    }

    @Transaction
    suspend fun upsertEventAndRecomputeSession(entity: MentionEventEntity, now: Long) {
        upsert(entity)
        recomputeSessionCounts(entity.sessionId, now)
    }

    @Query("DELETE FROM mention_events WHERE detectedAtEpochMs < :cutoffEpochMs")
    suspend fun deleteOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM mention_events WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)
}

@Dao
interface AlertSettingsDao {
    @Query("SELECT * FROM alert_settings WHERE userId = :userId")
    fun observeByUserId(userId: String): Flow<AlertSettingsEntity?>

    @Query("SELECT * FROM alert_settings WHERE userId = :userId")
    suspend fun getByUserId(userId: String): AlertSettingsEntity?

    @Upsert
    suspend fun upsert(entity: AlertSettingsEntity)

    @Query("DELETE FROM alert_settings WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)
}

@Dao
interface DeviceDao {
    @Query("SELECT * FROM devices WHERE userId = :userId AND isDeleted = 0 ORDER BY lastActiveEpochMs DESC")
    fun observeByUserId(userId: String): Flow<List<DeviceEntity>>

    @Query("SELECT * FROM devices WHERE deviceId = :deviceId AND isDeleted = 0")
    suspend fun getById(deviceId: String): DeviceEntity?

    @Query("SELECT * FROM devices WHERE deviceId = :deviceId")
    suspend fun getByIdIncludingDeleted(deviceId: String): DeviceEntity?

    @Upsert
    suspend fun upsert(entity: DeviceEntity)

    @Query("UPDATE devices SET isDeleted = 1, fcmToken = NULL, isActiveSession = 0, deletedAtEpochMs = :now, syncRevision = syncRevision + 1 WHERE deviceId = :deviceId")
    suspend fun softDeleteById(deviceId: String, now: Long)

    @Query("DELETE FROM devices WHERE deviceId = :deviceId")
    suspend fun deleteById(deviceId: String)

    @Query("DELETE FROM devices WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)
}

@Dao
interface PendingSyncDao {
    @Query("SELECT * FROM pending_sync ORDER BY createdAtEpochMs ASC")
    suspend fun getAllPending(): List<PendingSyncEntity>

    @Query("SELECT * FROM pending_sync WHERE userId = :userId ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingForUser(userId: String): List<PendingSyncEntity>

    @Query("SELECT * FROM pending_sync WHERE userId = :userId AND syncStatus IN ('PENDING', 'RETRYING') ORDER BY createdAtEpochMs ASC")
    suspend fun getSyncablePendingForUser(userId: String): List<PendingSyncEntity>

    @Query("SELECT * FROM pending_sync WHERE userId = :userId AND entityType = :entityType AND entityId = :entityId AND syncStatus IN ('PENDING', 'RETRYING') LIMIT 1")
    suspend fun findActiveByEntity(userId: String, entityType: String, entityId: String): PendingSyncEntity?

    @Query("SELECT COUNT(*) FROM pending_sync WHERE userId = :userId AND syncStatus = 'QUARANTINED'")
    fun observeQuarantinedCount(userId: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_sync")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(entity: PendingSyncEntity)

    @Transaction
    suspend fun enqueueCoalesced(entity: PendingSyncEntity) {
        if (entity.userId.startsWith("local_")) return
        val existing = findActiveByEntity(entity.userId, entity.entityType, entity.entityId)
        if (existing != null) {
            enqueue(
                existing.copy(
                    operation = entity.operation,
                    payloadJson = entity.payloadJson,
                    syncStatus = "PENDING",
                    lastErrorCode = null,
                    lastErrorMessage = null
                )
            )
        } else {
            enqueue(entity)
        }
    }

    @Query("DELETE FROM pending_sync WHERE syncId = :syncId")
    suspend fun deleteById(syncId: Long)

    @Query("DELETE FROM pending_sync WHERE userId = :userId")
    suspend fun deleteByUserId(userId: String)

    @Query("UPDATE pending_sync SET retryCount = retryCount + 1, lastAttemptAtEpochMs = :now, syncStatus = :status, lastErrorCode = :errorCode, lastErrorMessage = :errorMessage WHERE syncId = :syncId")
    suspend fun markFailure(syncId: Long, status: String, errorCode: String?, errorMessage: String?, now: Long)
}
