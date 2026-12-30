package com.meetingalert.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_profiles")
data class UserProfileEntity(
    @PrimaryKey val userId: String,
    val fullName: String,
    val preferredName: String,
    val aliases: List<String>,
    val rollNumber: String,
    val employeeId: String,
    val email: String,
    val updatedAtEpochMs: Long,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "meeting_profiles",
    indices = [Index(value = ["userId"]), Index(value = ["userId", "isActive"])]
)
data class MeetingProfileEntity(
    @PrimaryKey val profileId: String,
    val userId: String,
    val name: String,
    val description: String,
    val meetingTopic: String,
    val participantName: String,
    val aliases: List<String>,
    val identifier: String,
    val expectedContribution: String,
    val defaultPriority: String,
    val isEnabled: Boolean,
    val isActive: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long? = null
)

@Entity(
    tableName = "keywords",
    foreignKeys = [
        ForeignKey(
            entity = MeetingProfileEntity::class,
            parentColumns = ["profileId"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["profileId"])]
)
data class KeywordEntity(
    @PrimaryKey val keywordId: String,
    val profileId: String,
    val value: String,
    val category: String,
    val matchingMode: String,
    val priority: String,
    val isEnabled: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long = 0L,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long? = null
)

@Entity(
    tableName = "meeting_sessions",
    indices = [Index(value = ["userId"]), Index(value = ["profileId"]), Index(value = ["startedAtEpochMs"])]
)
data class MeetingSessionEntity(
    @PrimaryKey val sessionId: String,
    val userId: String,
    val profileId: String,
    val profileName: String,
    val meetingTitle: String,
    val platform: String,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    val monitoringHealth: String,
    val mentionCount: Int,
    val acknowledgedCount: Int,
    val resolvedCount: Int,
    val updatedAtEpochMs: Long = 0L,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long? = null
)

@Entity(
    tableName = "mention_events",
    foreignKeys = [
        ForeignKey(
            entity = MeetingSessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["userId"]),
        Index(value = ["sessionId"]),
        Index(value = ["profileId"]),
        Index(value = ["status"]),
        Index(value = ["detectedAtEpochMs"])
    ]
)
data class MentionEventEntity(
    @PrimaryKey val eventId: String,
    val userId: String,
    val sessionId: String,
    val profileId: String,
    val platform: String,
    val matchedKeyword: String,
    val category: String,
    val priority: String,
    val confidenceScore: Int,
    val captionContext: String?,
    val detectedAtEpochMs: Long,
    val status: String,
    val acknowledgedAtEpochMs: Long?,
    val resolvedAtEpochMs: Long?,
    val snoozedUntilEpochMs: Long?,
    val repetitionCount: Int,
    val source: String,
    val schemaVersion: Int,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long? = null
)

@Entity(tableName = "alert_settings")
data class AlertSettingsEntity(
    @PrimaryKey val userId: String,
    val soundEnabled: Boolean,
    val vibrationEnabled: Boolean,
    val repeatIntervalSeconds: Int,
    val maxRepetitions: Int,
    val escalationEnabled: Boolean,
    val quietHoursEnabled: Boolean,
    val quietHoursStartMinutes: Int,
    val quietHoursEndMinutes: Int,
    val retainCaptionContext: Boolean,
    val dataRetentionDays: Int,
    val updatedAtEpochMs: Long,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L
)

@Entity(
    tableName = "devices",
    indices = [Index(value = ["userId"])]
)
data class DeviceEntity(
    @PrimaryKey val deviceId: String,
    val userId: String,
    val deviceName: String,
    val deviceType: String,
    val fcmToken: String?,
    val lastActiveEpochMs: Long,
    val isCurrentDevice: Boolean,
    val isActiveSession: Boolean = true,
    val syncRevision: Long = 0L,
    val serverUpdatedAtEpochMs: Long = 0L,
    val isDeleted: Boolean = false,
    val deletedAtEpochMs: Long? = null
)

@Entity(
    tableName = "pending_sync",
    indices = [
        Index(value = ["entityType", "entityId"]),
        Index(value = ["userId", "syncStatus"])
    ]
)
data class PendingSyncEntity(
    @PrimaryKey(autoGenerate = true) val syncId: Long = 0,
    val userId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadJson: String,
    val retryCount: Int = 0,
    val lastAttemptAtEpochMs: Long? = null,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING",
    val lastErrorCode: String? = null,
    val lastErrorMessage: String? = null
)
