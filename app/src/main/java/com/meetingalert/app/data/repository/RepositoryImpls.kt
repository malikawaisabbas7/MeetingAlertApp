package com.meetingalert.app.data.repository

import android.content.Context
import android.os.Build
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.functions.FirebaseFunctionsException
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.data.local.dao.AlertSettingsDao
import com.meetingalert.app.data.local.dao.DeviceDao
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.dao.UserProfileDao
import com.meetingalert.app.data.local.datastore.UserPreferencesDataStore
import com.meetingalert.app.data.local.entity.DeviceEntity
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.mapper.tombstoneJson
import com.meetingalert.app.data.mapper.toDomain
import com.meetingalert.app.data.mapper.toEntity
import com.meetingalert.app.data.mapper.toJsonString
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.remote.firebase.FirestoreSyncRemoteDataSource
import com.meetingalert.app.data.sync.SyncWorker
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
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.DeviceRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.repository.PreferencesRepository
import com.meetingalert.app.domain.repository.UserProfileRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val userProfileDao: UserProfileDao
) : AuthRepository {

    override val isFirebaseConfigured: Boolean
        get() = firebaseAvailability.isConfigured

    private val firebaseUserFlow: Flow<UserAccount?> = callbackFlow {
        val auth = firebaseAvailability.authOrNull()
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val user = firebaseAuth.currentUser
            trySend(
                user?.let {
                    UserAccount(
                        userId = it.uid,
                        email = it.email.orEmpty(),
                        isEmailVerified = it.isEmailVerified,
                        isLocalDevSession = false
                    )
                }
            )
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override val currentUser: Flow<UserAccount?> = combine(
        firebaseUserFlow,
        preferencesDataStore.devLocalUserId,
        preferencesDataStore.devLocalEmail
    ) { firebaseUser, localId, localEmail ->
        firebaseUser ?: if (!localId.isNullOrBlank()) {
            UserAccount(
                userId = localId,
                email = localEmail ?: "dev@meetingalert.local",
                isEmailVerified = false,
                isLocalDevSession = true
            )
        } else {
            null
        }
    }

    override suspend fun signInWithEmail(email: String, password: String): AppResult<UserAccount> {
        val auth = firebaseAvailability.authOrNull()
            ?: return AppResult.Error("Firebase is not configured. Add google-services.json or use Development Local Mode.")
        return runCatching {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Authentication returned no user.")
            UserAccount(user.uid, user.email.orEmpty(), user.isEmailVerified, isLocalDevSession = false)
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(mapAuthError(it, AuthErrorContext.SIGN_IN), it) }
        )
    }

    override suspend fun registerWithEmail(email: String, password: String): AppResult<UserAccount> {
        val auth = firebaseAvailability.authOrNull()
            ?: return AppResult.Error("Firebase is not configured. Add google-services.json or use Development Local Mode.")
        return runCatching {
            val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Registration returned no user.")
            UserAccount(user.uid, user.email.orEmpty(), user.isEmailVerified, isLocalDevSession = false)
        }.fold(
            onSuccess = { AppResult.Success(it) },
            onFailure = { AppResult.Error(mapAuthError(it, AuthErrorContext.REGISTER), it) }
        )
    }

    override suspend fun updateDisplayName(displayName: String): AppResult<Unit> {
        val auth = firebaseAvailability.authOrNull()
            ?: return AppResult.Error("Firebase is not configured.")
        val user = auth.currentUser
            ?: return AppResult.Error("No authenticated user session found.")
        return runCatching {
            val request = UserProfileChangeRequest.Builder()
                .setDisplayName(displayName.trim())
                .build()
            user.updateProfile(request).await()
            Unit
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(mapAuthError(it, AuthErrorContext.PROFILE_UPDATE), it) }
        )
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> {
        val auth = firebaseAvailability.authOrNull()
            ?: return AppResult.Error("Firebase is not configured.")
        return try {
            auth.sendPasswordResetEmail(email.trim()).await()
            AppResult.Success(Unit)
        } catch (_: FirebaseAuthInvalidUserException) {
            // Anti-enumeration: do not reveal whether an email address is registered.
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(mapAuthError(e, AuthErrorContext.PASSWORD_RESET), e)
        }
    }

    private enum class AuthErrorContext { SIGN_IN, REGISTER, PROFILE_UPDATE, PASSWORD_RESET }

    private fun mapAuthError(throwable: Throwable, context: AuthErrorContext): String {
        return when (throwable) {
            is FirebaseNetworkException ->
                "Network unavailable. Please check your internet connection and try again."
            is FirebaseTooManyRequestsException ->
                "Too many attempts. Please wait a moment before trying again."
            is FirebaseAuthWeakPasswordException ->
                "Password is too weak. Please choose a stronger password with at least 6 characters."
            is FirebaseAuthUserCollisionException ->
                "An account with this email already exists. Try signing in instead."
            is FirebaseAuthInvalidCredentialsException -> when (context) {
                AuthErrorContext.SIGN_IN ->
                    "Incorrect email or password. Please check your details and try again."
                AuthErrorContext.REGISTER, AuthErrorContext.PASSWORD_RESET ->
                    "Please enter a valid email address."
                AuthErrorContext.PROFILE_UPDATE ->
                    "Could not update your profile name. Please try again."
            }
            is FirebaseAuthInvalidUserException -> when (context) {
                AuthErrorContext.SIGN_IN ->
                    "Incorrect email or password. Please check your details and try again."
                AuthErrorContext.PASSWORD_RESET ->
                    "If an account exists for this email address, password reset instructions will be sent shortly."
                else -> "Account session is no longer valid. Please sign in again."
            }
            is FirebaseAuthException -> when (throwable.errorCode) {
                "ERROR_USER_DISABLED" ->
                    "This account has been disabled. Please contact support."
                "ERROR_INVALID_EMAIL" ->
                    "Please enter a valid email address."
                "ERROR_EMAIL_ALREADY_IN_USE" ->
                    "An account with this email already exists. Try signing in instead."
                "ERROR_WEAK_PASSWORD" ->
                    "Password is too weak. Please choose a stronger password with at least 6 characters."
                "ERROR_USER_NOT_FOUND", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                    "Incorrect email or password. Please check your details and try again."
                else -> defaultErrorMessage(context)
            }
            else -> defaultErrorMessage(context)
        }
    }

    private fun defaultErrorMessage(context: AuthErrorContext): String = when (context) {
        AuthErrorContext.SIGN_IN -> "Sign in failed. Please try again."
        AuthErrorContext.REGISTER -> "Registration failed. Please try again."
        AuthErrorContext.PROFILE_UPDATE -> "Account created, but we couldn't finish saving your profile. Please tap Retry Setup."
        AuthErrorContext.PASSWORD_RESET -> "Could not process your password reset request. Please try again."
    }

    override suspend fun signInLocalDev(email: String): AppResult<UserAccount> {
        if (!BuildConfig.DEBUG) {
            return AppResult.Error("Local development mode is unavailable in release builds.")
        }
        val cleanEmail = email.trim().ifBlank { "dev@meetingalert.local" }
        val userId = "local_${cleanEmail.lowercase().hashCode().toUInt()}"
        preferencesDataStore.setDevLocalSession(userId, cleanEmail)
        return AppResult.Success(
            UserAccount(
                userId = userId,
                email = cleanEmail,
                isEmailVerified = false,
                isLocalDevSession = true
            )
        )
    }

    override suspend fun signOut(): AppResult<Unit> {
        firebaseAvailability.authOrNull()?.signOut()
        preferencesDataStore.setDevLocalSession(null, null)
        return AppResult.Success(Unit)
    }

    override suspend fun deleteAccount(): AppResult<Unit> {
        val auth = firebaseAvailability.authOrNull()
        val firebaseUser = auth?.currentUser
        if (firebaseUser == null) {
            preferencesDataStore.setDevLocalSession(null, null)
            return AppResult.Success(Unit)
        }
        val functions = firebaseAvailability.functionsOrNull()
            ?: return AppResult.Error("Cloud account deletion service is unavailable.")
        return try {
            val uid = firebaseUser.uid
            // Invoke trusted server-side deleteUserAccountData (deletes Firestore subcollections + Firebase Auth user)
            functions.getHttpsCallable("deleteUserAccountData").call().await()
            auth.signOut()
            userProfileDao.deleteByUserId(uid)
            preferencesDataStore.setDevLocalSession(null, null)
            AppResult.Success(Unit)
        } catch (e: FirebaseAuthInvalidUserException) {
            // Auth user was already deleted on the server (e.g. connection dropped after server deletion); finalize local cleanup.
            val uid = firebaseUser.uid
            auth.signOut()
            userProfileDao.deleteByUserId(uid)
            preferencesDataStore.setDevLocalSession(null, null)
            AppResult.Success(Unit)
        } catch (e: FirebaseAuthRecentLoginRequiredException) {
            AppResult.Error(
                message = "For security, please re-enter your password to delete your account.",
                throwable = e
            )
        } catch (e: FirebaseFunctionsException) {
            if (e.code == FirebaseFunctionsException.Code.UNAUTHENTICATED) {
                AppResult.Error(
                    message = "Session expired. Please re-enter your password to delete your account.",
                    throwable = e
                )
            } else {
                AppResult.Error(
                    message = "Cloud account deletion failed (${e.code.name}). Local data was preserved so you can retry.",
                    throwable = e
                )
            }
        } catch (e: Exception) {
            AppResult.Error(
                message = "Cloud account deletion failed (${e.message ?: "unknown error"}). Local data was preserved so you can retry.",
                throwable = e
            )
        }
    }

    override suspend fun reauthenticateAndDeleteAccount(password: String): AppResult<Unit> {
        val auth = firebaseAvailability.authOrNull()
        val firebaseUser = auth?.currentUser
            ?: return AppResult.Error("No signed-in Firebase account found.")
        val email = firebaseUser.email
            ?: return AppResult.Error("Account email is unavailable for re-authentication.")
        val functions = firebaseAvailability.functionsOrNull()
            ?: return AppResult.Error("Cloud account deletion service is unavailable.")
        return try {
            val credential = EmailAuthProvider.getCredential(email, password)
            firebaseUser.reauthenticate(credential).await()
            val uid = firebaseUser.uid
            functions.getHttpsCallable("deleteUserAccountData").call().await()
            auth.signOut()
            userProfileDao.deleteByUserId(uid)
            preferencesDataStore.setDevLocalSession(null, null)
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(e.message ?: "Re-authentication or cloud deletion failed.", e)
        }
    }
}

@Singleton
class UserProfileRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: UserProfileDao,
    private val pendingSyncDao: PendingSyncDao
) : UserProfileRepository {

    override fun observeUserProfile(userId: String): Flow<UserProfile?> =
        dao.observeByUserId(userId).map { it?.toDomain() }

    override suspend fun getUserProfile(userId: String): UserProfile? =
        dao.getByUserId(userId)?.toDomain()

    override suspend fun saveUserProfile(profile: UserProfile): AppResult<Unit> = runCatching {
        val existing = dao.getByUserId(profile.userId)
        val nextRev = (existing?.syncRevision ?: 0L) + 1L
        val updated = profile.copy(updatedAtEpochMs = System.currentTimeMillis())
        dao.upsert(updated.toEntity(syncRevision = nextRev, serverUpdatedAtEpochMs = existing?.serverUpdatedAtEpochMs ?: 0L))
        if (!updated.userId.startsWith("local_")) {
            val payload = JSONObject(updated.toJsonString()).put("syncRevision", nextRev).toString()
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = updated.userId,
                    entityType = "USER_PROFILE",
                    entityId = updated.userId,
                    operation = "UPSERT",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to save profile.", it) }
    )

    override suspend fun deleteUserProfile(userId: String): AppResult<Unit> = runCatching {
        dao.deleteByUserId(userId)
        if (!userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = userId,
                    entityType = "USER_PROFILE",
                    entityId = userId,
                    operation = "DELETE",
                    payloadJson = "{}"
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to delete profile.", it) }
    )
}

@Singleton
class MeetingProfileRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileDao: MeetingProfileDao,
    private val keywordDao: KeywordDao,
    private val pendingSyncDao: PendingSyncDao
) : MeetingProfileRepository {

    override fun observeProfiles(userId: String): Flow<List<MeetingProfile>> =
        profileDao.observeByUserId(userId).map { list -> list.map { it.toDomain() } }

    override fun observeActiveProfile(userId: String): Flow<MeetingProfile?> =
        profileDao.observeActive(userId).map { it?.toDomain() }

    override fun observeProfile(profileId: String): Flow<MeetingProfile?> =
        profileDao.observeById(profileId).map { it?.toDomain() }

    override suspend fun saveProfile(profile: MeetingProfile): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val existing = profileDao.getByIdIncludingDeleted(profile.profileId)
        val nextRev = (existing?.syncRevision ?: 0L) + 1L
        val updated = profile.copy(updatedAtEpochMs = now)
        profileDao.upsert(updated.toEntity(syncRevision = nextRev, serverUpdatedAtEpochMs = existing?.serverUpdatedAtEpochMs ?: 0L))
        if (!updated.userId.startsWith("local_")) {
            val payload = JSONObject(updated.toJsonString()).put("syncRevision", nextRev).toString()
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = updated.userId,
                    entityType = "MEETING_PROFILE",
                    entityId = updated.profileId,
                    operation = "UPSERT",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to save meeting profile.", it) }
    )

    override suspend fun deleteProfile(profileId: String): AppResult<Unit> = runCatching {
        val existing = profileDao.getById(profileId)
        val now = System.currentTimeMillis()
        profileDao.softDeleteById(profileId, now)
        if (existing != null && !existing.userId.startsWith("local_")) {
            val payload = tombstoneJson(
                userId = existing.userId,
                idField = "profileId",
                idValue = profileId,
                deletedAtEpochMs = now,
                syncRevision = existing.syncRevision + 1L
            )
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = existing.userId,
                    entityType = "MEETING_PROFILE",
                    entityId = profileId,
                    operation = "DELETE",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to delete meeting profile.", it) }
    )

    override suspend fun duplicateProfile(profileId: String): AppResult<MeetingProfile> = runCatching {
        val original = profileDao.getById(profileId)?.toDomain()
            ?: error("Meeting profile not found.")
        val now = System.currentTimeMillis()
        val newProfileId = "prof_${UUID.randomUUID()}"
        val copy = original.copy(
            profileId = newProfileId,
            name = "${original.name} (Copy)",
            isActive = false,
            createdAtEpochMs = now,
            updatedAtEpochMs = now
        )
        profileDao.upsert(copy.toEntity())
        val originalKeywords = keywordDao.getByProfile(profileId)
        val copiedKeywords = originalKeywords.map {
            it.copy(
                keywordId = "kw_${UUID.randomUUID()}",
                profileId = newProfileId,
                createdAtEpochMs = now,
                updatedAtEpochMs = now
            )
        }
        if (copiedKeywords.isNotEmpty()) {
            keywordDao.upsertAll(copiedKeywords)
        }
        if (!copy.userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = copy.userId,
                    entityType = "MEETING_PROFILE",
                    entityId = copy.profileId,
                    operation = "UPSERT",
                    payloadJson = copy.toJsonString()
                )
            )
            copiedKeywords.forEach { kw ->
                pendingSyncDao.enqueueCoalesced(
                    PendingSyncEntity(
                        userId = copy.userId,
                        entityType = "KEYWORD",
                        entityId = kw.keywordId,
                        operation = "UPSERT",
                        payloadJson = kw.toDomain().toJsonString()
                    )
                )
            }
            SyncWorker.enqueue(context)
        }
        copy
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(it.message ?: "Failed to duplicate profile.", it) }
    )

    private fun buildProfilePayload(entity: com.meetingalert.app.data.local.entity.MeetingProfileEntity): String =
        runCatching {
            JSONObject(entity.toDomain().toJsonString())
                .put("syncRevision", entity.syncRevision)
                .toString()
        }.getOrElse {
            val safeName = entity.name.replace("\\", "\\\\").replace("\"", "\\\"")
            """{"profileId":"${entity.profileId}","userId":"${entity.userId}","name":"$safeName","isActive":${entity.isActive},"isEnabled":${entity.isEnabled},"syncRevision":${entity.syncRevision}}"""
        }

    override suspend fun setActiveProfile(userId: String, profileId: String): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        profileDao.setActiveProfile(userId, profileId, now)
        if (!userId.startsWith("local_")) {
            profileDao.getByUserId(userId).forEach { entity ->
                pendingSyncDao.enqueueCoalesced(
                    PendingSyncEntity(
                        userId = userId,
                        entityType = "MEETING_PROFILE",
                        entityId = entity.profileId,
                        operation = "UPSERT",
                        payloadJson = buildProfilePayload(entity)
                    )
                )
            }
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to activate profile.", it) }
    )

    override suspend fun clearActiveProfile(userId: String): AppResult<Unit> = runCatching {
        val previouslyActiveIds = profileDao.getByUserId(userId)
            .filter { it.isActive }
            .map { it.profileId }
            .toSet()
        if (previouslyActiveIds.isEmpty()) return@runCatching

        val now = System.currentTimeMillis()
        profileDao.clearActive(userId, now)
        if (!userId.startsWith("local_")) {
            profileDao.getByUserId(userId)
                .filter { it.profileId in previouslyActiveIds }
                .forEach { entity ->
                    pendingSyncDao.enqueueCoalesced(
                        PendingSyncEntity(
                            userId = userId,
                            entityType = "MEETING_PROFILE",
                            entityId = entity.profileId,
                            operation = "UPSERT",
                            payloadJson = buildProfilePayload(entity)
                        )
                    )
                }
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to clear active profile.", it) }
    )

    override suspend fun setProfileEnabled(profileId: String, enabled: Boolean): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        profileDao.setEnabled(profileId, enabled, now)
        val updated = profileDao.getById(profileId)
        if (updated != null && !updated.userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = updated.userId,
                    entityType = "MEETING_PROFILE",
                    entityId = updated.profileId,
                    operation = "UPSERT",
                    payloadJson = buildProfilePayload(updated)
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to update profile status.", it) }
    )

    override fun observeKeywords(profileId: String): Flow<List<Keyword>> =
        keywordDao.observeByProfile(profileId).map { list -> list.map { it.toDomain() } }

    override suspend fun saveKeyword(keyword: Keyword): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val existing = keywordDao.getByIdIncludingDeleted(keyword.keywordId)
        val nextRev = (existing?.syncRevision ?: 0L) + 1L
        keywordDao.upsert(keyword.toEntity(updatedAtEpochMs = now, syncRevision = nextRev, serverUpdatedAtEpochMs = existing?.serverUpdatedAtEpochMs ?: 0L))
        val profile = profileDao.getById(keyword.profileId)
        if (profile != null && !profile.userId.startsWith("local_")) {
            val payload = JSONObject(keyword.toJsonString()).put("syncRevision", nextRev).toString()
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = profile.userId,
                    entityType = "KEYWORD",
                    entityId = keyword.keywordId,
                    operation = "UPSERT",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to save keyword.", it) }
    )

    override suspend fun deleteKeyword(keywordId: String): AppResult<Unit> = runCatching {
        val existing = keywordDao.getById(keywordId)
        val profile = existing?.let { profileDao.getById(it.profileId) }
        val now = System.currentTimeMillis()
        keywordDao.softDeleteById(keywordId, now)
        if (existing != null && profile != null && !profile.userId.startsWith("local_")) {
            val payload = tombstoneJson(
                userId = profile.userId,
                idField = "keywordId",
                idValue = keywordId,
                deletedAtEpochMs = now,
                syncRevision = existing.syncRevision + 1L,
                profileId = existing.profileId
            )
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = profile.userId,
                    entityType = "KEYWORD",
                    entityId = keywordId,
                    operation = "DELETE",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to delete keyword.", it) }
    )

    override suspend fun setKeywordEnabled(keywordId: String, enabled: Boolean): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        keywordDao.setEnabled(keywordId, enabled, now)
        val updated = keywordDao.getById(keywordId)
        val profile = updated?.let { profileDao.getById(it.profileId) }
        if (updated != null && profile != null && !profile.userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = profile.userId,
                    entityType = "KEYWORD",
                    entityId = updated.keywordId,
                    operation = "UPSERT",
                    payloadJson = updated.toDomain().toJsonString()
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to update keyword.", it) }
    )
}

@Singleton
internal fun buildSessionPayload(entity: MeetingSessionEntity): String {
    val json = runCatching {
        val base = entity.toDomain().toJsonString()
        if (base.isNullOrBlank()) null
        else JSONObject(base).put("syncRevision", entity.syncRevision).toString()
    }.getOrNull()
    if (!json.isNullOrBlank()) return json
    val ended = entity.endedAtEpochMs?.toString() ?: "null"
    return "{\"sessionId\":\"${entity.sessionId}\",\"userId\":\"${entity.userId}\"," +
        "\"profileId\":\"${entity.profileId}\",\"profileName\":\"${entity.profileName}\"," +
        "\"meetingTitle\":\"${entity.meetingTitle}\",\"platform\":\"${entity.platform}\"," +
        "\"startedAtEpochMs\":${entity.startedAtEpochMs},\"endedAtEpochMs\":$ended," +
        "\"monitoringHealth\":\"${entity.monitoringHealth}\",\"mentionCount\":${entity.mentionCount}," +
        "\"acknowledgedCount\":${entity.acknowledgedCount},\"resolvedCount\":${entity.resolvedCount}," +
        "\"updatedAtEpochMs\":${entity.updatedAtEpochMs},\"syncRevision\":${entity.syncRevision}}"
}

class MeetingSessionRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessionDao: MeetingSessionDao,
    private val pendingSyncDao: PendingSyncDao
) : MeetingSessionRepository {
    override fun observeSessions(userId: String): Flow<List<MeetingSession>> =
        sessionDao.observeByUserId(userId).map { list -> list.map { it.toDomain() } }

    override fun observeSession(sessionId: String): Flow<MeetingSession?> =
        sessionDao.observeById(sessionId).map { it?.toDomain() }

    override suspend fun saveSession(session: MeetingSession): AppResult<Unit> = runCatching {
        val merged = sessionDao.upsertPreservingCounts(session.toEntity())
        if (!merged.userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = merged.userId,
                    entityType = "MEETING_SESSION",
                    entityId = merged.sessionId,
                    operation = "UPSERT",
                    payloadJson = buildSessionPayload(merged)
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to save session.", it) }
    )

    // Intentionally local-only: retention cleanup prunes aged local Room history without deleting cloud history.
    override suspend fun deleteExpiredSessions(cutoffEpochMs: Long): AppResult<Int> = runCatching {
        sessionDao.deleteOlderThan(cutoffEpochMs)
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(it.message ?: "Failed to clean up sessions.", it) }
    )
}

@Singleton
class MentionEventRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventDao: MentionEventDao,
    private val sessionDao: MeetingSessionDao,
    private val pendingSyncDao: PendingSyncDao
) : MentionEventRepository {

    override fun observeEvents(userId: String): Flow<List<MentionEvent>> =
        eventDao.observeByUserId(userId).map { list -> list.map { it.toDomain() } }

    override fun observeEventsForSession(sessionId: String): Flow<List<MentionEvent>> =
        eventDao.observeBySession(sessionId).map { list -> list.map { it.toDomain() } }

    override fun observeUnacknowledgedCount(userId: String): Flow<Int> =
        eventDao.observeUnacknowledgedCount(userId)

    override suspend fun getEvent(eventId: String): MentionEvent? =
        eventDao.getById(eventId)?.toDomain()

    override suspend fun recordEvent(event: MentionEvent): AppResult<Unit> = runCatching {
        val now = System.currentTimeMillis()
        val inserted = eventDao.insertEventAndRecomputeSession(event.toEntity(), now)
        if (!inserted) return@runCatching
        if (!event.userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = event.userId,
                    entityType = "MENTION_EVENT",
                    entityId = event.eventId,
                    operation = "UPSERT",
                    payloadJson = event.toJsonString()
                )
            )
            sessionDao.getById(event.sessionId)?.let { updatedSession ->
                pendingSyncDao.enqueueCoalesced(
                    PendingSyncEntity(
                        userId = updatedSession.userId,
                        entityType = "MEETING_SESSION",
                        entityId = updatedSession.sessionId,
                        operation = "UPSERT",
                        payloadJson = buildSessionPayload(updatedSession)
                    )
                )
            }
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to record event.", it) }
    )

    override suspend fun updateEventStatus(
        eventId: String,
        newStatus: AlertStatus,
        snoozedUntilEpochMs: Long?
    ): AppResult<Unit> = runCatching {
        val currentEntity = eventDao.getById(eventId) ?: error("Event not found.")
        val current = currentEntity.toDomain()
        val nextRev = currentEntity.syncRevision + 1L
        val now = System.currentTimeMillis()
        val updated = current.copy(
            status = newStatus,
            acknowledgedAtEpochMs = if (newStatus == AlertStatus.ACKNOWLEDGED && current.acknowledgedAtEpochMs == null) now else current.acknowledgedAtEpochMs,
            resolvedAtEpochMs = if (newStatus == AlertStatus.RESOLVED) now else current.resolvedAtEpochMs,
            snoozedUntilEpochMs = if (newStatus == AlertStatus.SNOOZED) snoozedUntilEpochMs else null
        )
        eventDao.upsertEventAndRecomputeSession(
            updated.toEntity(syncRevision = nextRev, serverUpdatedAtEpochMs = currentEntity.serverUpdatedAtEpochMs),
            now
        )
        if (!updated.userId.startsWith("local_")) {
            val payload = JSONObject(updated.toJsonString()).put("syncRevision", nextRev).toString()
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = updated.userId,
                    entityType = "MENTION_EVENT",
                    entityId = updated.eventId,
                    operation = "UPSERT",
                    payloadJson = payload
                )
            )
            sessionDao.getById(updated.sessionId)?.let { updatedSession ->
                pendingSyncDao.enqueueCoalesced(
                    PendingSyncEntity(
                        userId = updatedSession.userId,
                        entityType = "MEETING_SESSION",
                        entityId = updatedSession.sessionId,
                        operation = "UPSERT",
                        payloadJson = buildSessionPayload(updatedSession)
                    )
                )
            }
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to update event status.", it) }
    )

    // Intentionally local-only: tracks local smart-alarm repetition attempts without generating Firestore write churn.
    override suspend fun incrementRepetitionCount(eventId: String): AppResult<Int> = runCatching {
        val current = eventDao.getById(eventId) ?: error("Event not found.")
        val nextCount = current.repetitionCount + 1
        eventDao.upsert(current.copy(repetitionCount = nextCount, status = AlertStatus.ALERTING.name))
        nextCount
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(it.message ?: "Failed to increment repetition.", it) }
    )

    // Intentionally local-only: data retention prunes aged local Room rows.
    override suspend fun deleteExpiredEvents(cutoffEpochMs: Long): AppResult<Int> = runCatching {
        eventDao.deleteOlderThan(cutoffEpochMs)
    }.fold(
        onSuccess = { AppResult.Success(it) },
        onFailure = { AppResult.Error(it.message ?: "Failed to clean up events.", it) }
    )
}

@Singleton
class AlertSettingsRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: AlertSettingsDao,
    private val pendingSyncDao: PendingSyncDao
) : AlertSettingsRepository {
    override fun observeSettings(userId: String): Flow<AlertSettings> =
        dao.observeByUserId(userId).map { it?.toDomain() ?: AlertSettings(userId = userId) }

    override suspend fun getSettings(userId: String): AlertSettings =
        dao.getByUserId(userId)?.toDomain() ?: AlertSettings(userId = userId)

    override suspend fun saveSettings(settings: AlertSettings): AppResult<Unit> = runCatching {
        val updated = settings.copy(updatedAtEpochMs = System.currentTimeMillis())
        dao.upsert(updated.toEntity())
        if (!updated.userId.startsWith("local_")) {
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = updated.userId,
                    entityType = "ALERT_SETTINGS",
                    entityId = "default",
                    operation = "UPSERT",
                    payloadJson = updated.toJsonString()
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to save alert settings.", it) }
    )
}

@Singleton
class DeviceRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deviceDao: DeviceDao,
    private val pendingSyncDao: PendingSyncDao,
    private val remoteDataSource: FirestoreSyncRemoteDataSource
) : DeviceRepository {

    private val currentDeviceId: String by lazy {
        "android_${Build.MANUFACTURER}_${Build.MODEL}".replace(" ", "_")
    }

    override fun observeDevices(userId: String): Flow<List<ConnectedDevice>> =
        deviceDao.observeByUserId(userId).map { list ->
            if (list.isEmpty()) {
                listOf(
                    ConnectedDevice(
                        deviceId = currentDeviceId,
                        userId = userId,
                        deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                        deviceType = "ANDROID",
                        fcmToken = null,
                        lastActiveEpochMs = System.currentTimeMillis(),
                        isCurrentDevice = true
                    )
                )
            } else {
                list.map { it.toDomain() }
            }
        }

    override suspend fun registerCurrentDevice(userId: String, fcmToken: String?): AppResult<Unit> {
        if (userId.startsWith("local_")) {
            return AppResult.Success(Unit)
        }
        return runCatching {
            val now = System.currentTimeMillis()
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}"
            deviceDao.upsert(
                DeviceEntity(
                    deviceId = currentDeviceId,
                    userId = userId,
                    deviceName = deviceName,
                    deviceType = "ANDROID",
                    fcmToken = fcmToken,
                    lastActiveEpochMs = now,
                    isCurrentDevice = true,
                    isActiveSession = true
                )
            )
            val payload = JSONObject().apply {
                put("deviceId", currentDeviceId)
                put("userId", userId)
                put("deviceName", deviceName)
                put("deviceType", "ANDROID")
                put("fcmToken", fcmToken ?: JSONObject.NULL)
                put("isActiveSession", true)
                put("lastActiveEpochMs", now)
            }.toString()
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = userId,
                    entityType = "DEVICE",
                    entityId = currentDeviceId,
                    operation = "UPSERT",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Failed to register device.", it) }
        )
    }

    override suspend fun clearCurrentDeviceToken(userId: String): AppResult<Unit> {
        if (userId.startsWith("local_")) {
            return AppResult.Success(Unit)
        }
        return runCatching {
            val existing = deviceDao.getById(currentDeviceId)
            if (existing != null && existing.userId == userId) {
                deviceDao.upsert(existing.copy(fcmToken = null, isActiveSession = false))
            }
            remoteDataSource.clearDeviceToken(userId, currentDeviceId)
        }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Error(it.message ?: "Failed to clear device token.", it) }
        )
    }

    override suspend fun removeDevice(deviceId: String): AppResult<Unit> = runCatching {
        val existing = deviceDao.getById(deviceId)
        val now = System.currentTimeMillis()
        deviceDao.softDeleteById(deviceId, now)
        if (existing != null && !existing.userId.startsWith("local_")) {
            val payload = tombstoneJson(
                userId = existing.userId,
                idField = "deviceId",
                idValue = deviceId,
                deletedAtEpochMs = now,
                syncRevision = existing.syncRevision + 1L
            )
            pendingSyncDao.enqueueCoalesced(
                PendingSyncEntity(
                    userId = existing.userId,
                    entityType = "DEVICE",
                    entityId = deviceId,
                    operation = "DELETE",
                    payloadJson = payload
                )
            )
            SyncWorker.enqueue(context)
        }
    }.fold(
        onSuccess = { AppResult.Success(Unit) },
        onFailure = { AppResult.Error(it.message ?: "Failed to remove device.", it) }
    )
}

@Singleton
class PreferencesRepositoryImpl @Inject constructor(
    private val dataStore: UserPreferencesDataStore
) : PreferencesRepository {
    override val themeMode: Flow<ThemeMode> = dataStore.themeMode
    override val onboardingCompleted: Flow<Boolean> = dataStore.onboardingCompleted
    override val monitoringStatus: Flow<MonitoringStatus> = dataStore.monitoringStatus

    override suspend fun setThemeMode(mode: ThemeMode) = dataStore.setThemeMode(mode)
    override suspend fun setOnboardingCompleted(completed: Boolean) = dataStore.setOnboardingCompleted(completed)
    override suspend fun setMonitoringStatus(status: MonitoringStatus) = dataStore.setMonitoringStatus(status)
}
