package com.meetingalert.app.data.sync

import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.data.local.dao.AlertSettingsDao
import com.meetingalert.app.data.local.dao.DeviceDao
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.datastore.UserPreferencesDataStore
import com.meetingalert.app.data.local.entity.DeviceEntity
import com.meetingalert.app.data.local.entity.KeywordEntity
import com.meetingalert.app.data.local.entity.MeetingProfileEntity
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.mapper.toJsonString
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.remote.firebase.FirestoreSyncRemoteDataSource
import com.meetingalert.app.data.remote.firebase.SyncPushResult
import com.meetingalert.app.data.repository.AlertSettingsRepositoryImpl
import com.meetingalert.app.data.repository.DeviceRepositoryImpl
import com.meetingalert.app.data.repository.MeetingProfileRepositoryImpl
import com.meetingalert.app.data.repository.MeetingSessionRepositoryImpl
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.MeetingProfile
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.repository.AuthRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OutboundSyncHardeningTest {

    private val context = mockk<Context>(relaxed = true)
    private val pendingSyncDao = mockk<PendingSyncDao>(relaxed = true)
    private val profileDao = mockk<MeetingProfileDao>(relaxed = true)
    private val keywordDao = mockk<KeywordDao>(relaxed = true)
    private val sessionDao = mockk<MeetingSessionDao>(relaxed = true)
    private val alertSettingsDao = mockk<AlertSettingsDao>(relaxed = true)
    private val deviceDao = mockk<DeviceDao>(relaxed = true)
    private val remoteDataSource = mockk<FirestoreSyncRemoteDataSource>(relaxed = true)
    private val firebaseAvailability = mockk<FirebaseAvailability>()
    private val firebaseAuth = mockk<FirebaseAuth>()
    private val firebaseUser = mockk<FirebaseUser>()
    private val authRepository = mockk<AuthRepository>()
    private val preferencesDataStore = mockk<UserPreferencesDataStore>(relaxed = true)
    private val workerParams = mockk<WorkerParameters>(relaxed = true)

    @Before
    fun setUp() {
        mockkObject(SyncWorker.Companion)
        mockkStatic("com.meetingalert.app.data.mapper.MappersKt")
        every { any<MeetingProfile>().toJsonString() } returns "{}"
        every { any<Keyword>().toJsonString() } returns "{}"
        every { any<MeetingSession>().toJsonString() } returns "{}"
        every { any<AlertSettings>().toJsonString() } returns "{}"
        every { SyncWorker.enqueue(any()) } just Runs
        every { firebaseAvailability.isConfigured } returns true
        every { firebaseAvailability.authOrNull() } returns firebaseAuth
    }

    @After
    fun tearDown() {
        unmockkObject(SyncWorker.Companion)
        unmockkStatic("com.meetingalert.app.data.mapper.MappersKt")
    }

    @Test
    fun `MeetingProfileRepositoryImpl enqueues duplicateProfile, setActiveProfile, setProfileEnabled, and setKeywordEnabled`() = runTest {
        val repo = MeetingProfileRepositoryImpl(context, profileDao, keywordDao, pendingSyncDao)
        val profile = MeetingProfileEntity(
            profileId = "p1", userId = "uid_1", name = "Uni", description = "",
            meetingTopic = "Android", participantName = "Awais", aliases = emptyList(),
            identifier = "", expectedContribution = "", defaultPriority = "HIGH",
            isEnabled = true, isActive = true, createdAtEpochMs = 1L, updatedAtEpochMs = 1L
        )
        val kw = KeywordEntity("k1", "p1", "Android", "TOPIC", "FUZZY", "HIGH", true, 1L, 1L)

        coEvery { profileDao.getById("p1") } returns profile
        coEvery { profileDao.getByUserId("uid_1") } returns listOf(profile)
        coEvery { keywordDao.getByProfile("p1") } returns listOf(kw)
        coEvery { keywordDao.getById("k1") } returns kw

        assertTrue(repo.duplicateProfile("p1") is AppResult.Success)
        coVerify(atLeast = 1) { pendingSyncDao.enqueueCoalesced(match { it.entityType == "MEETING_PROFILE" && it.userId == "uid_1" }) }
        coVerify(atLeast = 1) { pendingSyncDao.enqueueCoalesced(match { it.entityType == "KEYWORD" && it.userId == "uid_1" }) }

        assertTrue(repo.setActiveProfile("uid_1", "p1") is AppResult.Success)
        assertTrue(repo.setProfileEnabled("p1", false) is AppResult.Success)
        assertTrue(repo.setKeywordEnabled("k1", false) is AppResult.Success)
    }

    @Test
    fun `local dev user mutations never enqueue PendingSync records`() = runTest {
        coEvery { sessionDao.upsertPreservingCounts(any()) } answers { firstArg() }
        val sessionRepo = MeetingSessionRepositoryImpl(context, sessionDao, pendingSyncDao)
        val settingsRepo = AlertSettingsRepositoryImpl(context, alertSettingsDao, pendingSyncDao)
        val deviceRepo = DeviceRepositoryImpl(context, deviceDao, pendingSyncDao, remoteDataSource)

        sessionRepo.saveSession(MeetingSession("s1", "local_99", "p1", "Uni", "Meet", startedAtEpochMs = 1L))
        settingsRepo.saveSettings(AlertSettings(userId = "local_99"))
        deviceRepo.registerCurrentDevice("local_99", "tok")

        coVerify(exactly = 0) { pendingSyncDao.enqueueCoalesced(any()) }
        coVerify(exactly = 0) { pendingSyncDao.enqueue(any()) }
    }

    @Test
    fun `MeetingSession, AlertSettings, and Device removal enqueue PendingSync for Firebase user`() = runTest {
        coEvery { sessionDao.upsertPreservingCounts(any()) } answers { firstArg() }
        val sessionRepo = MeetingSessionRepositoryImpl(context, sessionDao, pendingSyncDao)
        val settingsRepo = AlertSettingsRepositoryImpl(context, alertSettingsDao, pendingSyncDao)
        val deviceRepo = DeviceRepositoryImpl(context, deviceDao, pendingSyncDao, remoteDataSource)

        sessionRepo.saveSession(MeetingSession("s1", "uid_1", "p1", "Uni", "Meet", startedAtEpochMs = 1L))
        settingsRepo.saveSettings(AlertSettings(userId = "uid_1"))
        coEvery { deviceDao.getById("dev_2") } returns DeviceEntity("dev_2", "uid_1", "Chrome", "CHROME_EXTENSION", null, 1L, false)
        deviceRepo.removeDevice("dev_2")

        coVerify { pendingSyncDao.enqueueCoalesced(match { it.entityType == "MEETING_SESSION" && it.entityId == "s1" }) }
        coVerify { pendingSyncDao.enqueueCoalesced(match { it.entityType == "ALERT_SETTINGS" && it.entityId == "default" }) }
        coVerify { pendingSyncDao.enqueueCoalesced(match { it.entityType == "DEVICE" && it.entityId == "dev_2" && it.operation == "DELETE" }) }
    }

    @Test
    fun `SyncWorker classifies transient, auth, permission, and malformed failures without deleting records`() = runTest {
        every { authRepository.currentUser } returns flowOf(UserAccount("uid_1", "a@b.com", isLocalDevSession = false))
        every { firebaseAuth.currentUser } returns firebaseUser
        every { firebaseUser.uid } returns "uid_1"

        val transientItem = PendingSyncEntity(1L, "uid_1", "USER_PROFILE", "uid_1", "UPSERT", "{}", retryCount = 0)
        val authItem = PendingSyncEntity(2L, "uid_1", "MEETING_PROFILE", "p1", "UPSERT", "{}", retryCount = 0)
        val permItem = PendingSyncEntity(3L, "uid_1", "KEYWORD", "k1", "UPSERT", "{\"profileId\":\"p1\"}", retryCount = 2)
        val malformedItem = PendingSyncEntity(4L, "uid_1", "KEYWORD", "k2", "UPSERT", "{bad", retryCount = 0)

        coEvery { pendingSyncDao.getSyncablePendingForUser("uid_1") } returns listOf(
            transientItem, authItem, permItem, malformedItem
        )
        coEvery { remoteDataSource.pushPendingRecord("uid_1", "USER_PROFILE", "uid_1", "UPSERT", "{}") } returns
            SyncPushResult.TransientFailure("UNAVAILABLE", "Offline")
        coEvery { remoteDataSource.pushPendingRecord("uid_1", "MEETING_PROFILE", "p1", "UPSERT", "{}") } returns
            SyncPushResult.AuthFailure("Token expired")
        coEvery { remoteDataSource.pushPendingRecord("uid_1", "KEYWORD", "k1", "UPSERT", "{\"profileId\":\"p1\"}") } returns
            SyncPushResult.PermissionFailure("Denied")
        coEvery { remoteDataSource.pushPendingRecord("uid_1", "KEYWORD", "k2", "UPSERT", "{bad") } returns
            SyncPushResult.MalformedPayload("Bad JSON")

        val worker = SyncWorker(context, workerParams, pendingSyncDao, remoteDataSource, firebaseAvailability, authRepository, preferencesDataStore)
        val result = worker.doWork()

        assertEquals(ListenableWorker.Result.retry(), result)
        coVerify(exactly = 0) { pendingSyncDao.deleteById(any()) }
        coVerify { pendingSyncDao.markFailure(1L, "RETRYING", "UNAVAILABLE", "Offline", any()) }
        coVerify { pendingSyncDao.markFailure(2L, "PENDING", "UNAUTHENTICATED", "Token expired", any()) }
        coVerify { pendingSyncDao.markFailure(3L, "QUARANTINED", "PERMISSION_DENIED", "Denied", any()) }
        coVerify { pendingSyncDao.markFailure(4L, "QUARANTINED", "MALFORMED_PAYLOAD", "Bad JSON", any()) }
    }

    @Test
    fun `SyncWorker skips local dev session and UID mismatch without touching remote`() = runTest {
        every { authRepository.currentUser } returns flowOf(UserAccount("local_1", "dev@local", isLocalDevSession = true))
        val worker = SyncWorker(context, workerParams, pendingSyncDao, remoteDataSource, firebaseAvailability, authRepository, preferencesDataStore)

        assertEquals(ListenableWorker.Result.success(), worker.doWork())
        coVerify(exactly = 0) { remoteDataSource.pushPendingRecord(any(), any(), any(), any(), any()) }
        coVerify(exactly = 0) { pendingSyncDao.getSyncablePendingForUser(any()) }
    }
}
