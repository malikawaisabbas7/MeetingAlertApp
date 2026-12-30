package com.meetingalert.app.domain.model

data class UserAccount(
    val userId: String,
    val email: String,
    val isEmailVerified: Boolean = false,
    val isLocalDevSession: Boolean = false
)

data class UserProfile(
    val userId: String,
    val fullName: String,
    val preferredName: String = "",
    val aliases: List<String> = emptyList(),
    val rollNumber: String = "",
    val employeeId: String = "",
    val email: String = "",
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class MeetingProfile(
    val profileId: String,
    val userId: String,
    val name: String,
    val description: String = "",
    val meetingTopic: String = "",
    val participantName: String = "",
    val aliases: List<String> = emptyList(),
    val identifier: String = "",
    val expectedContribution: String = "",
    val defaultPriority: AlertPriority = AlertPriority.HIGH,
    val isEnabled: Boolean = true,
    val isActive: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class Keyword(
    val keywordId: String,
    val profileId: String,
    val value: String,
    val category: KeywordCategory = KeywordCategory.CUSTOM,
    val matchingMode: MatchingMode = MatchingMode.CASE_INSENSITIVE,
    val priority: AlertPriority = AlertPriority.MEDIUM,
    val isEnabled: Boolean = true,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)

data class MeetingSession(
    val sessionId: String,
    val userId: String,
    val profileId: String,
    val profileName: String,
    val meetingTitle: String,
    val platform: MeetingPlatform = MeetingPlatform.GOOGLE_MEET,
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long? = null,
    val monitoringHealth: MonitoringStatus = MonitoringStatus.EXTENSION_NOT_INSTALLED,
    val mentionCount: Int = 0,
    val acknowledgedCount: Int = 0,
    val resolvedCount: Int = 0
)

data class MentionEvent(
    val eventId: String,
    val userId: String,
    val sessionId: String,
    val profileId: String,
    val platform: MeetingPlatform = MeetingPlatform.GOOGLE_MEET,
    val matchedKeyword: String,
    val category: EventCategory = EventCategory.GENERAL_MENTION,
    val priority: AlertPriority = AlertPriority.MEDIUM,
    val confidenceScore: Int,
    val captionContext: String? = null,
    val detectedAtEpochMs: Long = System.currentTimeMillis(),
    val status: AlertStatus = AlertStatus.DETECTED,
    val acknowledgedAtEpochMs: Long? = null,
    val resolvedAtEpochMs: Long? = null,
    val snoozedUntilEpochMs: Long? = null,
    val repetitionCount: Int = 0,
    val source: EventSource = EventSource.CHROME_EXTENSION,
    val schemaVersion: Int = CURRENT_EVENT_SCHEMA_VERSION
) {
    init {
        require(confidenceScore in 0..100) {
            "confidenceScore must be between 0 and 100, got $confidenceScore"
        }
    }

    companion object {
        const val CURRENT_EVENT_SCHEMA_VERSION = 1
    }
}

data class AlertSettings(
    val userId: String,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val repeatIntervalSeconds: Int = 30,
    val maxRepetitions: Int = 5,
    val escalationEnabled: Boolean = true,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartMinutes: Int = 22 * 60,
    val quietHoursEndMinutes: Int = 7 * 60,
    val retainCaptionContext: Boolean = true,
    val dataRetentionDays: Int = 30,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)

data class ConnectedDevice(
    val deviceId: String,
    val userId: String,
    val deviceName: String,
    val deviceType: String,
    val fcmToken: String?,
    val lastActiveEpochMs: Long,
    val isCurrentDevice: Boolean = false
)
