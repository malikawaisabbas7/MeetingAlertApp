package com.meetingalert.app.domain.model

enum class AlertPriority(val level: Int) {
    CRITICAL(4),
    HIGH(3),
    MEDIUM(2),
    LOW(1)
}

enum class AlertStatus {
    DETECTED,
    ALERTING,
    ACKNOWLEDGED,
    SNOOZED,
    RESOLVED,
    DISMISSED,
    EXPIRED;

    val isTerminal: Boolean
        get() = this == RESOLVED || this == DISMISSED || this == EXPIRED

    val requiresRepetition: Boolean
        get() = this == DETECTED || this == ALERTING
}

enum class KeywordCategory {
    NAME,
    ALIAS,
    IDENTIFIER,
    TOPIC,
    PROJECT,
    TECHNICAL_TERM,
    PHRASE,
    CUSTOM
}

enum class MatchingMode {
    EXACT,
    CASE_INSENSITIVE,
    FUZZY,
    PHRASE
}

enum class MeetingPlatform {
    GOOGLE_MEET,
    MICROSOFT_TEAMS,
    ZOOM,
    OTHER,
    SIMULATOR
}

enum class EventCategory {
    DIRECT_REQUEST,
    NAME_MENTION,
    IDENTIFIER_MENTION,
    TOPIC_DISCUSSION,
    TASK_ASSIGNMENT,
    GENERAL_MENTION
}

enum class EventSource {
    CHROME_EXTENSION,
    ANDROID_SIMULATOR,
    FCM_PUSH
}

enum class MonitoringStatus {
    NOT_CONNECTED,
    EXTENSION_NOT_INSTALLED,
    EXTENSION_CONNECTED,
    MONITORING_ACTIVE,
    MONITORING_PAUSED,
    CAPTIONS_UNAVAILABLE,
    SYNC_PENDING,
    CONNECTION_ERROR
}

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}
