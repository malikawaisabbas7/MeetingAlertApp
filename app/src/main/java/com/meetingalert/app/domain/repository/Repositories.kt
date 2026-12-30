package com.meetingalert.app.domain.repository

import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.ConnectedDevice
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.MeetingProfile
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.domain.model.ThemeMode
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.model.UserProfile
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUser: Flow<UserAccount?>
    val isFirebaseConfigured: Boolean
    suspend fun signInWithEmail(email: String, password: String): AppResult<UserAccount>
    suspend fun registerWithEmail(email: String, password: String): AppResult<UserAccount>
    suspend fun updateDisplayName(displayName: String): AppResult<Unit>
    suspend fun sendPasswordReset(email: String): AppResult<Unit>
    suspend fun signInLocalDev(email: String): AppResult<UserAccount>
    suspend fun signOut(): AppResult<Unit>
    suspend fun deleteAccount(): AppResult<Unit>
    suspend fun reauthenticateAndDeleteAccount(password: String): AppResult<Unit>
}

interface UserProfileRepository {
    fun observeUserProfile(userId: String): Flow<UserProfile?>
    suspend fun getUserProfile(userId: String): UserProfile?
    suspend fun saveUserProfile(profile: UserProfile): AppResult<Unit>
    suspend fun deleteUserProfile(userId: String): AppResult<Unit>
}

interface MeetingProfileRepository {
    fun observeProfiles(userId: String): Flow<List<MeetingProfile>>
    fun observeActiveProfile(userId: String): Flow<MeetingProfile?>
    fun observeProfile(profileId: String): Flow<MeetingProfile?>
    suspend fun saveProfile(profile: MeetingProfile): AppResult<Unit>
    suspend fun deleteProfile(profileId: String): AppResult<Unit>
    suspend fun duplicateProfile(profileId: String): AppResult<MeetingProfile>
    suspend fun setActiveProfile(userId: String, profileId: String): AppResult<Unit>
    suspend fun clearActiveProfile(userId: String): AppResult<Unit>
    suspend fun setProfileEnabled(profileId: String, enabled: Boolean): AppResult<Unit>

    fun observeKeywords(profileId: String): Flow<List<Keyword>>
    suspend fun saveKeyword(keyword: Keyword): AppResult<Unit>
    suspend fun deleteKeyword(keywordId: String): AppResult<Unit>
    suspend fun setKeywordEnabled(keywordId: String, enabled: Boolean): AppResult<Unit>
}

interface MeetingSessionRepository {
    fun observeSessions(userId: String): Flow<List<MeetingSession>>
    fun observeSession(sessionId: String): Flow<MeetingSession?>
    suspend fun saveSession(session: MeetingSession): AppResult<Unit>
    suspend fun deleteExpiredSessions(cutoffEpochMs: Long): AppResult<Int>
}

interface MentionEventRepository {
    fun observeEvents(userId: String): Flow<List<MentionEvent>>
    fun observeEventsForSession(sessionId: String): Flow<List<MentionEvent>>
    fun observeUnacknowledgedCount(userId: String): Flow<Int>
    suspend fun getEvent(eventId: String): MentionEvent?
    suspend fun recordEvent(event: MentionEvent): AppResult<Unit>
    suspend fun updateEventStatus(
        eventId: String,
        newStatus: AlertStatus,
        snoozedUntilEpochMs: Long? = null
    ): AppResult<Unit>
    suspend fun incrementRepetitionCount(eventId: String): AppResult<Int>
    suspend fun deleteExpiredEvents(cutoffEpochMs: Long): AppResult<Int>
}

interface AlertSettingsRepository {
    fun observeSettings(userId: String): Flow<AlertSettings>
    suspend fun getSettings(userId: String): AlertSettings
    suspend fun saveSettings(settings: AlertSettings): AppResult<Unit>
}

interface DeviceRepository {
    fun observeDevices(userId: String): Flow<List<ConnectedDevice>>
    suspend fun registerCurrentDevice(userId: String, fcmToken: String?): AppResult<Unit>
    suspend fun clearCurrentDeviceToken(userId: String): AppResult<Unit>
    suspend fun removeDevice(deviceId: String): AppResult<Unit>
}

interface PreferencesRepository {
    val themeMode: Flow<ThemeMode>
    val onboardingCompleted: Flow<Boolean>
    val monitoringStatus: Flow<MonitoringStatus>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setMonitoringStatus(status: MonitoringStatus)
}
