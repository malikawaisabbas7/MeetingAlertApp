package com.meetingalert.app.data.session

import android.content.Context
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.data.local.dao.AlertSettingsDao
import com.meetingalert.app.data.local.dao.DeviceDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.dao.UserProfileDao
import com.meetingalert.app.data.local.datastore.UserPreferencesDataStore
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.mapper.toEntity
import com.meetingalert.app.data.mapper.toJsonString
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.sync.FirestoreInboundSyncManager
import com.meetingalert.app.data.sync.SyncWorker
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.model.UserProfile
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.DeviceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates authenticated Firebase session lifecycle, FCM token registration,
 * SyncWorker isolation, and local user-data cleanup on sign-out or account deletion.
 */
@Singleton
class SessionLifecycleCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val firebaseAvailability: FirebaseAvailability,
    private val authRepository: AuthRepository,
    private val deviceRepository: DeviceRepository,
    private val pendingSyncDao: PendingSyncDao,
    private val userProfileDao: UserProfileDao,
    private val meetingProfileDao: MeetingProfileDao,
    private val meetingSessionDao: MeetingSessionDao,
    private val mentionEventDao: MentionEventDao,
    private val alertSettingsDao: AlertSettingsDao,
    private val deviceDao: DeviceDao,
    private val inboundSyncManager: FirestoreInboundSyncManager,
    private val preferencesDataStore: UserPreferencesDataStore
) {
    private val lifecycleMutex = Mutex()

    @Volatile
    private var lastInitializedUid: String? = null

    suspend fun onAuthenticatedSessionActive(user: UserAccount) = lifecycleMutex.withLock {
        if (user.isLocalDevSession) {
            // Local dev sessions must never register FCM tokens or push to Firestore.
            lastInitializedUid = null
            inboundSyncManager.stop()
            return@withLock
        }

        val firebaseUser = firebaseAvailability.authOrNull()?.currentUser
        val firebaseUid = firebaseUser?.uid
        if (firebaseUid.isNullOrBlank() || firebaseUid != user.userId) {
            return@withLock
        }

        // Recover missing local/remote UserProfile if process died mid-registration
        // after Firebase Auth account creation succeeded.
        ensureUserProfileExists(
            userId = firebaseUid,
            displayName = firebaseUser.displayName,
            email = firebaseUser.email ?: user.email
        )

        if (lastInitializedUid != firebaseUid) {
            val token = runCatching {
                firebaseAvailability.messagingOrNull()?.token?.await()
            }.getOrNull()
            deviceRepository.registerCurrentDevice(firebaseUid, token)
            lastInitializedUid = firebaseUid
        }

        inboundSyncManager.start(firebaseUid)

        if (pendingSyncDao.getPendingForUser(firebaseUid).isNotEmpty()) {
            SyncWorker.enqueue(context)
        }
    }

    private suspend fun ensureUserProfileExists(
        userId: String,
        displayName: String?,
        email: String
    ) {
        if (userProfileDao.getByUserId(userId) != null) return
        val fallbackName = displayName?.trim()?.takeIf { it.isNotEmpty() }
            ?: email.substringBefore("@").trim().takeIf { it.isNotEmpty() }
            ?: "Meeting Alert User"
        val profile = UserProfile(
            userId = userId,
            fullName = fallbackName,
            email = email.trim()
        )
        userProfileDao.upsert(profile.toEntity(syncRevision = 1L, serverUpdatedAtEpochMs = 0L))
        val payload = runCatching {
            JSONObject(profile.toJsonString()).put("syncRevision", 1L).toString()
        }.getOrElse {
            val safeName = profile.fullName.replace("\\", "\\\\").replace("\"", "\\\"")
            val safeEmail = profile.email.replace("\\", "\\\\").replace("\"", "\\\"")
            """{"userId":"${profile.userId}","fullName":"$safeName","email":"$safeEmail","syncRevision":1}"""
        }
        pendingSyncDao.enqueueCoalesced(
            PendingSyncEntity(
                userId = userId,
                entityType = "USER_PROFILE",
                entityId = userId,
                operation = "UPSERT",
                payloadJson = payload
            )
        )
    }

    suspend fun signOut(): AppResult<Unit> = lifecycleMutex.withLock {
        val firebaseUid = firebaseAvailability.authOrNull()?.currentUser?.uid
        lastInitializedUid = null
        inboundSyncManager.stop()
        SyncWorker.cancel(context)

        if (!firebaseUid.isNullOrBlank()) {
            // Best-effort token cleanup while Firebase session is still authenticated.
            runCatching { deviceRepository.clearCurrentDeviceToken(firebaseUid) }
        }

        val result = authRepository.signOut()
        preferencesDataStore.setLastSyncTimestamp(0L)
        result
    }

    suspend fun deleteAccount(): AppResult<Unit> = lifecycleMutex.withLock {
        val firebaseUid = firebaseAvailability.authOrNull()?.currentUser?.uid
        inboundSyncManager.stop()
        SyncWorker.cancel(context)

        if (!firebaseUid.isNullOrBlank()) {
            runCatching { deviceRepository.clearCurrentDeviceToken(firebaseUid) }
        }

        val result = authRepository.deleteAccount()
        if (result is AppResult.Success) {
            lastInitializedUid = null
            if (!firebaseUid.isNullOrBlank()) {
                purgeLocalUserData(firebaseUid)
            }
            preferencesDataStore.setLastSyncTimestamp(0L)
        }
        result
    }

    suspend fun reauthenticateAndDeleteAccount(password: String): AppResult<Unit> = lifecycleMutex.withLock {
        val firebaseUid = firebaseAvailability.authOrNull()?.currentUser?.uid
        inboundSyncManager.stop()
        SyncWorker.cancel(context)

        val result = authRepository.reauthenticateAndDeleteAccount(password)
        if (result is AppResult.Success) {
            lastInitializedUid = null
            if (!firebaseUid.isNullOrBlank()) {
                purgeLocalUserData(firebaseUid)
            }
            preferencesDataStore.setLastSyncTimestamp(0L)
        }
        result
    }

    private suspend fun purgeLocalUserData(userId: String) {
        pendingSyncDao.deleteByUserId(userId)
        mentionEventDao.deleteByUserId(userId)
        meetingSessionDao.deleteByUserId(userId)
        meetingProfileDao.deleteByUserId(userId)
        alertSettingsDao.deleteByUserId(userId)
        deviceDao.deleteByUserId(userId)
        userProfileDao.deleteByUserId(userId)
    }
}
