package com.meetingalert.app.data.mapper

import com.meetingalert.app.data.local.entity.AlertSettingsEntity
import com.meetingalert.app.data.local.entity.DeviceEntity
import com.meetingalert.app.data.local.entity.KeywordEntity
import com.meetingalert.app.data.local.entity.MeetingProfileEntity
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.MentionEventEntity
import com.meetingalert.app.data.local.entity.UserProfileEntity
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.ConnectedDevice
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.EventSource
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MeetingProfile
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.domain.model.UserProfile
import org.json.JSONArray
import org.json.JSONObject

private inline fun <reified T : Enum<T>> safeEnumValueOf(raw: String, default: T): T =
    runCatching { enumValueOf<T>(raw) }.getOrDefault(default)

fun UserProfileEntity.toDomain(): UserProfile = UserProfile(
    userId = userId,
    fullName = fullName,
    preferredName = preferredName,
    aliases = aliases,
    rollNumber = rollNumber,
    employeeId = employeeId,
    email = email,
    updatedAtEpochMs = updatedAtEpochMs
)

fun UserProfile.toEntity(
    syncRevision: Long = 0L,
    serverUpdatedAtEpochMs: Long = 0L
): UserProfileEntity = UserProfileEntity(
    userId = userId,
    fullName = fullName,
    preferredName = preferredName,
    aliases = aliases,
    rollNumber = rollNumber,
    employeeId = employeeId,
    email = email,
    updatedAtEpochMs = updatedAtEpochMs,
    syncRevision = syncRevision,
    serverUpdatedAtEpochMs = serverUpdatedAtEpochMs
)

fun MeetingProfileEntity.toDomain(): MeetingProfile = MeetingProfile(
    profileId = profileId,
    userId = userId,
    name = name,
    description = description,
    meetingTopic = meetingTopic,
    participantName = participantName,
    aliases = aliases,
    identifier = identifier,
    expectedContribution = expectedContribution,
    defaultPriority = safeEnumValueOf(defaultPriority, AlertPriority.HIGH),
    isEnabled = isEnabled,
    isActive = isActive,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs
)

fun MeetingProfile.toEntity(
    syncRevision: Long = 0L,
    serverUpdatedAtEpochMs: Long = 0L
): MeetingProfileEntity = MeetingProfileEntity(
    profileId = profileId,
    userId = userId,
    name = name,
    description = description,
    meetingTopic = meetingTopic,
    participantName = participantName,
    aliases = aliases,
    identifier = identifier,
    expectedContribution = expectedContribution,
    defaultPriority = defaultPriority.name,
    isEnabled = isEnabled,
    isActive = isActive,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncRevision = syncRevision,
    serverUpdatedAtEpochMs = serverUpdatedAtEpochMs
)

fun KeywordEntity.toDomain(): Keyword = Keyword(
    keywordId = keywordId,
    profileId = profileId,
    value = value,
    category = safeEnumValueOf(category, KeywordCategory.CUSTOM),
    matchingMode = safeEnumValueOf(matchingMode, MatchingMode.CASE_INSENSITIVE),
    priority = safeEnumValueOf(priority, AlertPriority.MEDIUM),
    isEnabled = isEnabled,
    createdAtEpochMs = createdAtEpochMs
)

fun Keyword.toEntity(
    updatedAtEpochMs: Long = createdAtEpochMs,
    syncRevision: Long = 0L,
    serverUpdatedAtEpochMs: Long = 0L
): KeywordEntity = KeywordEntity(
    keywordId = keywordId,
    profileId = profileId,
    value = value,
    category = category.name,
    matchingMode = matchingMode.name,
    priority = priority.name,
    isEnabled = isEnabled,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    syncRevision = syncRevision,
    serverUpdatedAtEpochMs = serverUpdatedAtEpochMs
)

fun MeetingSessionEntity.toDomain(): MeetingSession = MeetingSession(
    sessionId = sessionId,
    userId = userId,
    profileId = profileId,
    profileName = profileName,
    meetingTitle = meetingTitle,
    platform = safeEnumValueOf(platform, MeetingPlatform.GOOGLE_MEET),
    startedAtEpochMs = startedAtEpochMs,
    endedAtEpochMs = endedAtEpochMs,
    monitoringHealth = safeEnumValueOf(monitoringHealth, MonitoringStatus.EXTENSION_NOT_INSTALLED),
    mentionCount = mentionCount,
    acknowledgedCount = acknowledgedCount,
    resolvedCount = resolvedCount
)

fun MeetingSession.toEntity(
    updatedAtEpochMs: Long = System.currentTimeMillis(),
    syncRevision: Long = 0L,
    serverUpdatedAtEpochMs: Long = 0L
): MeetingSessionEntity = MeetingSessionEntity(
    sessionId = sessionId,
    userId = userId,
    profileId = profileId,
    profileName = profileName,
    meetingTitle = meetingTitle,
    platform = platform.name,
    startedAtEpochMs = startedAtEpochMs,
    endedAtEpochMs = endedAtEpochMs,
    monitoringHealth = monitoringHealth.name,
    mentionCount = mentionCount,
    acknowledgedCount = acknowledgedCount,
    resolvedCount = resolvedCount,
    updatedAtEpochMs = updatedAtEpochMs,
    syncRevision = syncRevision,
    serverUpdatedAtEpochMs = serverUpdatedAtEpochMs
)

fun MentionEventEntity.toDomain(): MentionEvent = MentionEvent(
    eventId = eventId,
    userId = userId,
    sessionId = sessionId,
    profileId = profileId,
    platform = safeEnumValueOf(platform, MeetingPlatform.GOOGLE_MEET),
    matchedKeyword = matchedKeyword,
    category = safeEnumValueOf(category, EventCategory.GENERAL_MENTION),
    priority = safeEnumValueOf(priority, AlertPriority.MEDIUM),
    confidenceScore = confidenceScore.coerceIn(0, 100),
    captionContext = captionContext,
    detectedAtEpochMs = detectedAtEpochMs,
    status = safeEnumValueOf(status, AlertStatus.DETECTED),
    acknowledgedAtEpochMs = acknowledgedAtEpochMs,
    resolvedAtEpochMs = resolvedAtEpochMs,
    snoozedUntilEpochMs = snoozedUntilEpochMs,
    repetitionCount = repetitionCount,
    source = safeEnumValueOf(source, EventSource.CHROME_EXTENSION),
    schemaVersion = schemaVersion
)

fun MentionEvent.toEntity(
    syncRevision: Long = 0L,
    serverUpdatedAtEpochMs: Long = 0L
): MentionEventEntity = MentionEventEntity(
    eventId = eventId,
    userId = userId,
    sessionId = sessionId,
    profileId = profileId,
    platform = platform.name,
    matchedKeyword = matchedKeyword,
    category = category.name,
    priority = priority.name,
    confidenceScore = confidenceScore,
    captionContext = captionContext,
    detectedAtEpochMs = detectedAtEpochMs,
    status = status.name,
    acknowledgedAtEpochMs = acknowledgedAtEpochMs,
    resolvedAtEpochMs = resolvedAtEpochMs,
    snoozedUntilEpochMs = snoozedUntilEpochMs,
    repetitionCount = repetitionCount,
    source = source.name,
    schemaVersion = schemaVersion,
    syncRevision = syncRevision,
    serverUpdatedAtEpochMs = serverUpdatedAtEpochMs
)

fun AlertSettingsEntity.toDomain(): AlertSettings = AlertSettings(
    userId = userId,
    soundEnabled = soundEnabled,
    vibrationEnabled = vibrationEnabled,
    repeatIntervalSeconds = repeatIntervalSeconds,
    maxRepetitions = maxRepetitions,
    escalationEnabled = escalationEnabled,
    quietHoursEnabled = quietHoursEnabled,
    quietHoursStartMinutes = quietHoursStartMinutes,
    quietHoursEndMinutes = quietHoursEndMinutes,
    retainCaptionContext = retainCaptionContext,
    dataRetentionDays = dataRetentionDays,
    updatedAtEpochMs = updatedAtEpochMs
)

fun AlertSettings.toEntity(
    syncRevision: Long = 0L,
    serverUpdatedAtEpochMs: Long = 0L
): AlertSettingsEntity = AlertSettingsEntity(
    userId = userId,
    soundEnabled = soundEnabled,
    vibrationEnabled = vibrationEnabled,
    repeatIntervalSeconds = repeatIntervalSeconds,
    maxRepetitions = maxRepetitions,
    escalationEnabled = escalationEnabled,
    quietHoursEnabled = quietHoursEnabled,
    quietHoursStartMinutes = quietHoursStartMinutes,
    quietHoursEndMinutes = quietHoursEndMinutes,
    retainCaptionContext = retainCaptionContext,
    dataRetentionDays = dataRetentionDays,
    updatedAtEpochMs = updatedAtEpochMs,
    syncRevision = syncRevision,
    serverUpdatedAtEpochMs = serverUpdatedAtEpochMs
)

/**
 * Serializes domain objects to Firestore-compatible Maps following EVENT_CONTRACT.md.
 */
fun MentionEvent.toFirestoreMap(): Map<String, Any?> = mapOf(
    "schemaVersion" to schemaVersion,
    "eventId" to eventId,
    "userId" to userId,
    "sessionId" to sessionId,
    "profileId" to profileId,
    "platform" to platform.name,
    "matchedKeyword" to matchedKeyword,
    "category" to category.name,
    "priority" to priority.name,
    "confidenceScore" to confidenceScore,
    "captionContext" to captionContext,
    "detectedAtEpochMs" to detectedAtEpochMs,
    "status" to status.name,
    "acknowledgedAtEpochMs" to acknowledgedAtEpochMs,
    "resolvedAtEpochMs" to resolvedAtEpochMs,
    "snoozedUntilEpochMs" to snoozedUntilEpochMs,
    "repetitionCount" to repetitionCount,
    "source" to source.name
)

fun UserProfile.toJsonString(): String = JSONObject().apply {
    put("userId", userId)
    put("fullName", fullName)
    put("preferredName", preferredName)
    put("aliases", JSONArray(aliases))
    put("rollNumber", rollNumber)
    put("employeeId", employeeId)
    put("email", email)
    put("updatedAtEpochMs", updatedAtEpochMs)
}.toString()

fun MeetingProfile.toJsonString(): String = JSONObject().apply {
    put("profileId", profileId)
    put("userId", userId)
    put("name", name)
    put("description", description)
    put("meetingTopic", meetingTopic)
    put("participantName", participantName)
    put("aliases", JSONArray(aliases))
    put("identifier", identifier)
    put("expectedContribution", expectedContribution)
    put("defaultPriority", defaultPriority.name)
    put("isEnabled", isEnabled)
    put("isActive", isActive)
    put("createdAtEpochMs", createdAtEpochMs)
    put("updatedAtEpochMs", updatedAtEpochMs)
}.toString()

fun MentionEvent.toJsonString(): String = JSONObject(toFirestoreMap()).toString()

fun DeviceEntity.toDomain(): ConnectedDevice = ConnectedDevice(
    deviceId = deviceId,
    userId = userId,
    deviceName = deviceName,
    deviceType = deviceType,
    fcmToken = fcmToken,
    lastActiveEpochMs = lastActiveEpochMs,
    isCurrentDevice = isCurrentDevice
)

fun Keyword.toJsonString(): String = JSONObject().apply {
    put("keywordId", keywordId)
    put("profileId", profileId)
    put("value", value)
    put("category", category.name)
    put("matchingMode", matchingMode.name)
    put("priority", priority.name)
    put("isEnabled", isEnabled)
    put("createdAtEpochMs", createdAtEpochMs)
    put("updatedAtEpochMs", System.currentTimeMillis())
}.toString()

fun MeetingSession.toJsonString(): String = JSONObject().apply {
    put("sessionId", sessionId)
    put("userId", userId)
    put("profileId", profileId)
    put("profileName", profileName)
    put("meetingTitle", meetingTitle)
    put("platform", platform.name)
    put("startedAtEpochMs", startedAtEpochMs)
    put("endedAtEpochMs", endedAtEpochMs ?: JSONObject.NULL)
    put("monitoringHealth", monitoringHealth.name)
    put("mentionCount", mentionCount)
    put("acknowledgedCount", acknowledgedCount)
    put("resolvedCount", resolvedCount)
    put("updatedAtEpochMs", System.currentTimeMillis())
}.toString()

fun tombstoneJson(
    userId: String,
    idField: String,
    idValue: String,
    deletedAtEpochMs: Long,
    syncRevision: Long,
    profileId: String? = null
): String = buildString {
    append("{\"userId\":\"").append(userId.replace("\"", "\\\"")).append("\"")
    append(",\"").append(idField).append("\":\"").append(idValue.replace("\"", "\\\"")).append("\"")
    if (profileId != null) {
        append(",\"profileId\":\"").append(profileId.replace("\"", "\\\"")).append("\"")
    }
    append(",\"isDeleted\":true")
    append(",\"deletedAtEpochMs\":").append(deletedAtEpochMs)
    append(",\"syncRevision\":").append(syncRevision)
    append("}")
}

fun AlertSettings.toJsonString(): String = JSONObject().apply {
    put("userId", userId)
    put("soundEnabled", soundEnabled)
    put("vibrationEnabled", vibrationEnabled)
    put("repeatIntervalSeconds", repeatIntervalSeconds)
    put("maxRepetitions", maxRepetitions)
    put("escalationEnabled", escalationEnabled)
    put("quietHoursEnabled", quietHoursEnabled)
    put("quietHoursStartMinutes", quietHoursStartMinutes)
    put("quietHoursEndMinutes", quietHoursEndMinutes)
    put("retainCaptionContext", retainCaptionContext)
    put("dataRetentionDays", dataRetentionDays)
    put("updatedAtEpochMs", updatedAtEpochMs)
}.toString()
