package com.meetingalert.app.data.repository

import android.content.Context
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.entity.MeetingProfileEntity
import com.meetingalert.app.data.local.entity.PendingSyncEntity
import com.meetingalert.app.data.sync.SyncWorker
import com.meetingalert.app.domain.detection.CaptionDetectionEngine
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.model.MeetingProfile
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.usecase.EvaluateCaptionUseCase
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import com.meetingalert.app.presentation.simulator.SimulatorViewModel
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.slot
import io.mockk.unmockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileEligibilityAndSyncTest {

    private val testDispatcher = StandardTestDispatcher()
    private val context = mockk<Context>(relaxed = true)
    private val profileDao = mockk<MeetingProfileDao>(relaxed = true)
    private val keywordDao = mockk<KeywordDao>(relaxed = true)
    private val pendingSyncDao = mockk<PendingSyncDao>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        mockkObject(SyncWorker.Companion)
        every { SyncWorker.enqueue(any()) } just Runs
    }

    @After
    fun tearDown() {
        unmockkObject(SyncWorker.Companion)
        Dispatchers.resetMain()
    }

    @Test
    fun setActiveProfile_enqueuesPendingSyncForUpdatedProfiles() = runTest {
        val repo = MeetingProfileRepositoryImpl(context, profileDao, keywordDao, pendingSyncDao)
        val p1 = MeetingProfileEntity(
            profileId = "p1", userId = "uid_1", name = "Uni", description = "",
            meetingTopic = "Android", participantName = "Awais", aliases = emptyList(),
            identifier = "12345", expectedContribution = "", defaultPriority = "HIGH",
            isEnabled = true, isActive = true, createdAtEpochMs = 100L, updatedAtEpochMs = 200L,
            syncRevision = 3L
        )
        coEvery { profileDao.getByUserId("uid_1") } returns listOf(p1)

        repo.setActiveProfile("uid_1", "p1")

        coVerify(exactly = 1) { profileDao.setActiveProfile("uid_1", "p1", any()) }
        coVerify(exactly = 1) {
            pendingSyncDao.enqueueCoalesced(match {
                it.userId == "uid_1" &&
                    it.entityType == "MEETING_PROFILE" &&
                    it.entityId == "p1" &&
                    it.payloadJson.contains("\"syncRevision\":3")
            })
        }
    }

    @Test
    fun setProfileEnabled_updatesDaoAndEnqueuesPendingSync() = runTest {
        val repo = MeetingProfileRepositoryImpl(context, profileDao, keywordDao, pendingSyncDao)
        val updated = MeetingProfileEntity(
            profileId = "p1", userId = "uid_1", name = "Uni", description = "",
            meetingTopic = "Android", participantName = "Awais", aliases = emptyList(),
            identifier = "12345", expectedContribution = "", defaultPriority = "HIGH",
            isEnabled = false, isActive = true, createdAtEpochMs = 100L, updatedAtEpochMs = 200L,
            syncRevision = 4L
        )
        coEvery { profileDao.getById("p1") } returns updated

        repo.setProfileEnabled("p1", false)

        coVerify(exactly = 1) { profileDao.setEnabled("p1", false, any()) }
        val slot = slot<PendingSyncEntity>()
        coVerify(exactly = 1) { pendingSyncDao.enqueueCoalesced(capture(slot)) }
        assertTrue(
            slot.captured.entityId == "p1" &&
                slot.captured.userId == "uid_1" &&
                slot.captured.payloadJson.contains("\"syncRevision\":4")
        )
    }

    @Test
    fun simulator_blocksEventGenerationWhenNoActiveProfileOrDisabled() = runTest {
        val authRepo = mockk<AuthRepository>()
        val profileRepo = mockk<MeetingProfileRepository>()
        val sessionRepo = mockk<MeetingSessionRepository>(relaxed = true)
        every { sessionRepo.observeSession(any()) } returns flowOf(null)
        val eventRepo = mockk<MentionEventRepository>(relaxed = true)
        val settingsRepo = mockk<AlertSettingsRepository>()
        val notificationManager = mockk<AlertNotificationManager>(relaxed = true)
        val scheduler = mockk<AlertRepetitionScheduler>(relaxed = true)

        every { authRepo.currentUser } returns flowOf(UserAccount("uid_1", "awais@test.com"))
        coEvery { settingsRepo.getSettings("uid_1") } returns AlertSettings("uid_1")

        // Case 1: no active profile
        every { profileRepo.observeActiveProfile("uid_1") } returns flowOf(null)
        val vmNoProfile = SimulatorViewModel(
            authRepo, profileRepo, sessionRepo, eventRepo, settingsRepo,
            EvaluateCaptionUseCase(CaptionDetectionEngine()), notificationManager, scheduler
        )
        vmNoProfile.runCaption("Awais please explain")
        advanceUntilIdle()
        assertTrue(vmNoProfile.statusMessage.value?.contains("No active meeting profile") == true)
        coVerify(exactly = 0) { eventRepo.recordEvent(any()) }

        // Case 2: active but disabled profile
        val disabledProfile = MeetingProfile(
            profileId = "p1", userId = "uid_1", name = "Uni",
            isActive = true, isEnabled = false, defaultPriority = AlertPriority.HIGH
        )
        every { profileRepo.observeActiveProfile("uid_1") } returns flowOf(disabledProfile)
        val vmDisabled = SimulatorViewModel(
            authRepo, profileRepo, sessionRepo, eventRepo, settingsRepo,
            EvaluateCaptionUseCase(CaptionDetectionEngine()), notificationManager, scheduler
        )
        vmDisabled.runCaption("Awais please explain")
        advanceUntilIdle()
        assertTrue(vmDisabled.statusMessage.value?.contains("paused") == true)
        coVerify(exactly = 0) { eventRepo.recordEvent(any()) }
    }

    @Test
    fun simulator_generatesEventWhenActiveProfileIsEnabled() = runTest {
        val authRepo = mockk<AuthRepository>()
        val profileRepo = mockk<MeetingProfileRepository>()
        val sessionRepo = mockk<MeetingSessionRepository>(relaxed = true)
        every { sessionRepo.observeSession(any()) } returns flowOf(null)
        val eventRepo = mockk<MentionEventRepository>(relaxed = true)
        val settingsRepo = mockk<AlertSettingsRepository>()
        val notificationManager = mockk<AlertNotificationManager>(relaxed = true)
        val scheduler = mockk<AlertRepetitionScheduler>(relaxed = true)

        val enabledProfile = MeetingProfile(
            profileId = "p1", userId = "uid_1", name = "Uni",
            isActive = true, isEnabled = true, defaultPriority = AlertPriority.HIGH
        )
        every { authRepo.currentUser } returns flowOf(UserAccount("uid_1", "awais@test.com"))
        every { profileRepo.observeActiveProfile("uid_1") } returns flowOf(enabledProfile)
        every { profileRepo.observeKeywords("p1") } returns flowOf(emptyList())
        coEvery { settingsRepo.getSettings("uid_1") } returns AlertSettings("uid_1")

        val vm = SimulatorViewModel(
            authRepo, profileRepo, sessionRepo, eventRepo, settingsRepo,
            EvaluateCaptionUseCase(CaptionDetectionEngine()), notificationManager, scheduler
        )
        vm.runCaption("Roll number 12345 please verify")
        advanceUntilIdle()

        assertTrue(vm.statusMessage.value?.contains("Generated") == true)
        coVerify(atLeast = 1) { eventRepo.recordEvent(any()) }
    }

    @Test
    fun clearActiveProfile_preservesEnabledAndEnqueuesUpdatedRevision() = runTest {
        val repo = MeetingProfileRepositoryImpl(context, profileDao, keywordDao, pendingSyncDao)
        val activeBefore = MeetingProfileEntity(
            profileId = "p1", userId = "uid_1", name = "Uni", description = "",
            meetingTopic = "Android", participantName = "Awais", aliases = emptyList(),
            identifier = "12345", expectedContribution = "", defaultPriority = "HIGH",
            isEnabled = true, isActive = true, createdAtEpochMs = 100L, updatedAtEpochMs = 200L,
            syncRevision = 5L
        )
        val inactiveAfter = activeBefore.copy(isActive = false, syncRevision = 6L)
        coEvery { profileDao.getByUserId("uid_1") } returnsMany listOf(
            listOf(activeBefore),
            listOf(inactiveAfter)
        )

        repo.clearActiveProfile("uid_1")

        coVerify(exactly = 1) { profileDao.clearActive("uid_1", any()) }
        val slot = slot<PendingSyncEntity>()
        coVerify(exactly = 1) { pendingSyncDao.enqueueCoalesced(capture(slot)) }
        assertTrue(slot.captured.entityId == "p1")
        assertTrue(slot.captured.payloadJson.contains("\"isActive\":false"))
        assertTrue(slot.captured.payloadJson.contains("\"isEnabled\":true"))
        assertTrue(slot.captured.payloadJson.contains("\"syncRevision\":6"))
    }

    @Test
    fun clearActiveProfile_whenNothingActive_doesNotEnqueueDuplicateSync() = runTest {
        val repo = MeetingProfileRepositoryImpl(context, profileDao, keywordDao, pendingSyncDao)
        val alreadyInactive = MeetingProfileEntity(
            profileId = "p1", userId = "uid_1", name = "Uni", description = "",
            meetingTopic = "Android", participantName = "Awais", aliases = emptyList(),
            identifier = "12345", expectedContribution = "", defaultPriority = "HIGH",
            isEnabled = true, isActive = false, createdAtEpochMs = 100L, updatedAtEpochMs = 200L,
            syncRevision = 6L
        )
        coEvery { profileDao.getByUserId("uid_1") } returns listOf(alreadyInactive)

        repo.clearActiveProfile("uid_1")

        coVerify(exactly = 0) { profileDao.clearActive(any(), any()) }
        coVerify(exactly = 0) { pendingSyncDao.enqueueCoalesced(any()) }
    }
}
