package com.meetingalert.app.data.session

import android.content.Context
import androidx.work.WorkManager
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.messaging.FirebaseMessaging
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
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.remote.firebase.FirestoreSyncRemoteDataSource
import com.meetingalert.app.data.repository.DeviceRepositoryImpl
import com.meetingalert.app.data.sync.FirestoreInboundSyncManager
import com.meetingalert.app.data.sync.SyncWorker
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.DeviceRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionLifecycleAndAuthTest {

    private val context = mockk<Context>(relaxed = true)
    private val firebaseAvailability = mockk<FirebaseAvailability>()
    private val firebaseAuth = mockk<FirebaseAuth>()
    private val firebaseUser = mockk<FirebaseUser>()
    private val firebaseMessaging = mockk<FirebaseMessaging>()
    private val authRepository = mockk<AuthRepository>(relaxed = true)
    private val deviceRepository = mockk<DeviceRepository>(relaxed = true)
    private val pendingSyncDao = mockk<PendingSyncDao>(relaxed = true)
    private val userProfileDao = mockk<UserProfileDao>(relaxed = true)
    private val meetingProfileDao = mockk<MeetingProfileDao>(relaxed = true)
    private val meetingSessionDao = mockk<MeetingSessionDao>(relaxed = true)
    private val mentionEventDao = mockk<MentionEventDao>(relaxed = true)
    private val alertSettingsDao = mockk<AlertSettingsDao>(relaxed = true)
    private val deviceDao = mockk<DeviceDao>(relaxed = true)
    private val inboundSyncManager = mockk<FirestoreInboundSyncManager>(relaxed = true)
    private val preferencesDataStore = mockk<UserPreferencesDataStore>(relaxed = true)

    private lateinit var coordinator: SessionLifecycleCoordinator

    @Before
    fun setUp() {
        mockkObject(SyncWorker.Companion)
        every { SyncWorker.enqueue(any()) } just Runs
        every { SyncWorker.cancel(any()) } just Runs
        every { firebaseAvailability.authOrNull() } returns firebaseAuth
        every { firebaseAvailability.messagingOrNull() } returns firebaseMessaging
        every { firebaseUser.displayName } returns null
        every { firebaseUser.email } returns "test@example.com"
        coEvery { userProfileDao.getByUserId(any()) } returns mockk(relaxed = true)

        coordinator = SessionLifecycleCoordinator(
            context = context,
            firebaseAvailability = firebaseAvailability,
            authRepository = authRepository,
            deviceRepository = deviceRepository,
            pendingSyncDao = pendingSyncDao,
            userProfileDao = userProfileDao,
            meetingProfileDao = meetingProfileDao,
            meetingSessionDao = meetingSessionDao,
            mentionEventDao = mentionEventDao,
            alertSettingsDao = alertSettingsDao,
            deviceDao = deviceDao,
            inboundSyncManager = inboundSyncManager,
            preferencesDataStore = preferencesDataStore
        )
    }

    @After
    fun tearDown() {
        unmockkObject(SyncWorker.Companion)
    }

    @Test
    fun `firebase sign-in registers FCM token and enqueues pending sync for matching UID`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_123"
        every { firebaseMessaging.token } returns Tasks.forResult("fcm_token_abc")
        coEvery { pendingSyncDao.getPendingForUser("uid_123") } returns listOf(
            PendingSyncEntity(1, "uid_123", "USER_PROFILE", "uid_123", "UPSERT", "{}")
        )

        val user = UserAccount("uid_123", "test@example.com", isLocalDevSession = false)
        coordinator.onAuthenticatedSessionActive(user)

        coVerify(exactly = 1) { deviceRepository.registerCurrentDevice("uid_123", "fcm_token_abc") }
        io.mockk.verify(exactly = 1) { inboundSyncManager.start("uid_123") }
        coVerify(exactly = 1) { pendingSyncDao.getPendingForUser("uid_123") }
    }

    @Test
    fun `restoring same authenticated session does not re-register token redundantly`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_123"
        every { firebaseMessaging.token } returns Tasks.forResult("fcm_token_abc")
        coEvery { pendingSyncDao.getPendingForUser("uid_123") } returns emptyList()

        val user = UserAccount("uid_123", "test@example.com", isLocalDevSession = false)
        coordinator.onAuthenticatedSessionActive(user)
        coordinator.onAuthenticatedSessionActive(user)

        coVerify(exactly = 1) { deviceRepository.registerCurrentDevice("uid_123", "fcm_token_abc") }
    }

    @Test
    fun `local dev session is isolated from FCM token registration and pending sync`() = runTest {
        val localUser = UserAccount("local_123", "dev@meetingalert.local", isLocalDevSession = true)
        coordinator.onAuthenticatedSessionActive(localUser)

        coVerify(exactly = 0) { deviceRepository.registerCurrentDevice(any(), any()) }
        coVerify(exactly = 0) { pendingSyncDao.getPendingForUser(any()) }

        val remote = mockk<FirestoreSyncRemoteDataSource>(relaxed = true)
        val realDeviceRepo = DeviceRepositoryImpl(context, deviceDao, pendingSyncDao, remote)
        val result = realDeviceRepo.registerCurrentDevice("local_123", "token")
        assertTrue(result is AppResult.Success)
        coVerify(exactly = 0) { pendingSyncDao.enqueue(any()) }
    }

    @Test
    fun `uid mismatch prevents device registration and sync`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_other"

        val user = UserAccount("uid_123", "test@example.com", isLocalDevSession = false)
        coordinator.onAuthenticatedSessionActive(user)

        coVerify(exactly = 0) { deviceRepository.registerCurrentDevice(any(), any()) }
        coVerify(exactly = 0) { pendingSyncDao.getPendingForUser(any()) }
    }

    @Test
    fun `signOut cancels SyncWorker, clears device token, signs out, and resets sync timestamp`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_123"
        coEvery { authRepository.signOut() } returns AppResult.Success(Unit)

        val result = coordinator.signOut()

        assertTrue(result is AppResult.Success)
        verify(exactly = 1) { inboundSyncManager.stop() }
        verify(exactly = 1) { SyncWorker.cancel(context) }
        coVerify(exactly = 1) { deviceRepository.clearCurrentDeviceToken("uid_123") }
        coVerify(exactly = 1) { authRepository.signOut() }
        coVerify(exactly = 1) { preferencesDataStore.setLastSyncTimestamp(0L) }
    }

    @Test
    fun `session switch registers new user without deleting previous user pending records`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_A"
        every { firebaseMessaging.token } returns Tasks.forResult("tok_A")
        coEvery { pendingSyncDao.getPendingForUser(any()) } returns emptyList()
        coEvery { authRepository.signOut() } returns AppResult.Success(Unit)

        coordinator.onAuthenticatedSessionActive(UserAccount("uid_A", "a@test.com"))
        coordinator.signOut()

        every { firebaseUser.uid } returns "uid_B"
        every { firebaseMessaging.token } returns Tasks.forResult("tok_B")
        coordinator.onAuthenticatedSessionActive(UserAccount("uid_B", "b@test.com"))

        coVerify(exactly = 1) { deviceRepository.registerCurrentDevice("uid_A", "tok_A") }
        coVerify(exactly = 1) { deviceRepository.registerCurrentDevice("uid_B", "tok_B") }
        coVerify(exactly = 0) { pendingSyncDao.deleteByUserId(any()) }
    }

    @Test
    fun `deleteAccount requiring reauthentication preserves local data and returns error`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_123"
        val reauthEx = mockk<FirebaseAuthRecentLoginRequiredException>(relaxed = true)
        coEvery { authRepository.deleteAccount() } returns AppResult.Error("Re-auth required", reauthEx)

        val result = coordinator.deleteAccount()

        assertTrue(result is AppResult.Error)
        assertEquals(reauthEx, (result as AppResult.Error).throwable)
        coVerify(exactly = 0) { userProfileDao.deleteByUserId(any()) }
        coVerify(exactly = 0) { meetingProfileDao.deleteByUserId(any()) }
        coVerify(exactly = 0) { pendingSyncDao.deleteByUserId(any()) }
    }

    @Test
    fun `reauthenticateAndDeleteAccount purges local user data only after success`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_123"
        coEvery { authRepository.reauthenticateAndDeleteAccount("secret123") } returns AppResult.Success(Unit)

        val result = coordinator.reauthenticateAndDeleteAccount("secret123")

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { pendingSyncDao.deleteByUserId("uid_123") }
        coVerify(exactly = 1) { mentionEventDao.deleteByUserId("uid_123") }
        coVerify(exactly = 1) { meetingSessionDao.deleteByUserId("uid_123") }
        coVerify(exactly = 1) { meetingProfileDao.deleteByUserId("uid_123") }
        coVerify(exactly = 1) { alertSettingsDao.deleteByUserId("uid_123") }
        coVerify(exactly = 1) { userProfileDao.deleteByUserId("uid_123") }
    }

    @Test
    fun `onAuthenticatedSessionActive recovers missing userProfile after process death`() = runTest {
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_recover"
        every { firebaseUser.displayName } returns "Awais Abbas"
        every { firebaseUser.email } returns "awais@test.com"
        every { firebaseMessaging.token } returns Tasks.forResult("tok_r")
        coEvery { userProfileDao.getByUserId("uid_recover") } returns null
        coEvery { pendingSyncDao.getPendingForUser("uid_recover") } returns emptyList()

        coordinator.onAuthenticatedSessionActive(UserAccount("uid_recover", "awais@test.com"))

        coVerify(exactly = 1) {
            userProfileDao.upsert(match {
                it.userId == "uid_recover" && it.fullName == "Awais Abbas" && it.email == "awais@test.com"
            })
        }
        coVerify(exactly = 1) {
            pendingSyncDao.enqueueCoalesced(match {
                it.userId == "uid_recover" && it.entityType == "USER_PROFILE" && it.operation == "UPSERT"
            })
        }
    }
}
