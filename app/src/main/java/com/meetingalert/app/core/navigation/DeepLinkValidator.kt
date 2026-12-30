package com.meetingalert.app.core.navigation

/**
 * Validates untrusted notification deep-link extras at the Activity boundary.
 * Accepts generated IDs such as "sim_evt_<uuid>" and Firestore document IDs ([A-Za-z0-9_-]).
 */
object DeepLinkValidator {
    const val MAX_EVENT_ID_LENGTH = 128
    private val EVENT_ID_PATTERN = Regex("^[A-Za-z0-9_-]+$")

    fun sanitizeEventId(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.length > MAX_EVENT_ID_LENGTH) return null
        if (!EVENT_ID_PATTERN.matches(trimmed)) return null
        return trimmed
    }
}

