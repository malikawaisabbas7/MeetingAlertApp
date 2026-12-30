package com.meetingalert.app.presentation

import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.model.MeetingSession
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.model.UserAccount
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.usecase.AcknowledgeMentionUseCase
import com.meetingalert.app.domain.usecase.DismissMentionUseCase
import com.meetingalert.app.domain.usecase.ResolveMentionUseCase
import com.meetingalert.app.domain.usecase.SnoozeMentionUseCase
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import com.meetingalert.app.presentation.alerts.AlertsViewModel
import com.meetingalert.app.presentation.history.HistoryFilter
import com.meetingalert.app.presentation.history.HistoryViewModel
import com.meetingalert.app.presentation.keywords.KeywordsViewModel
import androidx.lifecycle.SavedStateHandle
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelRegressionTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `KeywordsViewModel detects duplicates case-insensitively and filters by search query`() = runTest {
        val keywordsFlow = MutableStateFlow(
            listOf(
                Keyword("k1", "p1", "Awais", KeywordCategory.NAME, MatchingMode.FUZZY, AlertPriority.HIGH),
                Keyword("k2", "p1", "Kotlin", KeywordCategory.TECHNICAL_TERM, MatchingMode.CASE_INSENSITIVE, AlertPriority.MEDIUM)
            )
        )
        val repo = mockk<MeetingProfileRepository>(relaxed = true)
        every { repo.observeProfile("p1") } returns MutableStateFlow(null)
        every { repo.observeKeywords("p1") } returns keywordsFlow

        val vm = KeywordsViewModel(SavedStateHandle(mapOf("profileId" to "p1")), repo)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { vm.keywords.collect() }

        assertTrue(vm.isDuplicate("awais"))
        assertFalse(vm.isDuplicate("Android"))

        vm.onQueryChange("kot")
        assertEquals(1, vm.keywords.value.size)
        assertEquals("Kotlin", vm.keywords.value.first().value)

        vm.addKeyword("  awais ", KeywordCategory.NAME, MatchingMode.FUZZY, AlertPriority.HIGH)
        coVerify(exactly = 0) { repo.saveKeyword(any()) }

        job.cancel()
    }

    @Test
    fun `HistoryViewModel filters by query and UNRESOLVED status`() = runTest {
        val user = UserAccount("u1", "a@b.com")
        val authRepo = mockk<AuthRepository>()
        every { authRepo.currentUser } returns MutableStateFlow(user)

        val now = System.currentTimeMillis()
        val sessionsFlow = MutableStateFlow(
            listOf(
                MeetingSession("s1", "u1", "p1", "Uni", "Android Viva", startedAtEpochMs = now, mentionCount = 2, resolvedCount = 1),
                MeetingSession("s2", "u1", "p2", "Work", "Sprint Sync", startedAtEpochMs = now - 172_800_000L, mentionCount = 1, resolvedCount = 1)
            )
        )
        val sessionRepo = mockk<MeetingSessionRepository>()
        every { sessionRepo.observeSessions("u1") } returns sessionsFlow

        val vm = HistoryViewModel(authRepo, sessionRepo)
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { vm.sessions.collect() }

        assertEquals(2, vm.sessions.value.size)

        vm.onFilterChange(HistoryFilter.UNRESOLVED)
        assertEquals(1, vm.sessions.value.size)
        assertEquals("s1", vm.sessions.value.first().sessionId)

        vm.onFilterChange(HistoryFilter.ALL)
        vm.onQueryChange("sprint")
        assertEquals(1, vm.sessions.value.size)
        assertEquals("s2", vm.sessions.value.first().sessionId)

        job.cancel()
    }

    @Test
    fun `AlertsViewModel acknowledge cancels repetitions and notification`() = runTest {
        val user = UserAccount("u1", "a@b.com")
        val authRepo = mockk<AuthRepository>()
        every { authRepo.currentUser } returns MutableStateFlow(user)

        val eventRepo = mockk<MentionEventRepository>()
        every { eventRepo.observeEvents("u1") } returns MutableStateFlow(
            listOf(MentionEvent("e1", "u1", "s1", "p1", matchedKeyword = "Awais", confidenceScore = 95, status = AlertStatus.ALERTING))
        )
        coEvery { eventRepo.updateEventStatus("e1", AlertStatus.ACKNOWLEDGED, null) } returns AppResult.Success(Unit)

        val notifManager = mockk<AlertNotificationManager>(relaxed = true)
        val scheduler = mockk<AlertRepetitionScheduler>(relaxed = true)

        val vm = AlertsViewModel(
            authRepository = authRepo,
            eventRepository = eventRepo,
            acknowledgeMention = AcknowledgeMentionUseCase(eventRepo),
            snoozeMention = SnoozeMentionUseCase(eventRepo),
            resolveMention = ResolveMentionUseCase(eventRepo),
            dismissMention = DismissMentionUseCase(eventRepo),
            notificationManager = notifManager,
            repetitionScheduler = scheduler
        )
        vm.acknowledge("e1")

        coVerify(exactly = 1) { eventRepo.updateEventStatus("e1", AlertStatus.ACKNOWLEDGED, null) }
        verify(exactly = 1) { scheduler.cancelRepetitions("e1") }
        verify(exactly = 1) { notifManager.cancelAlertNotification("e1") }
    }

    @Test
    fun `AlertsViewModel snooze schedules repetition and cancels active notification`() = runTest {
        val user = UserAccount("u1", "a@b.com")
        val authRepo = mockk<AuthRepository>()
        every { authRepo.currentUser } returns MutableStateFlow(user)

        val eventRepo = mockk<MentionEventRepository>()
        every { eventRepo.observeEvents("u1") } returns MutableStateFlow(emptyList())
        coEvery { eventRepo.updateEventStatus("e1", AlertStatus.SNOOZED, any()) } returns AppResult.Success(Unit)

        val notifManager = mockk<AlertNotificationManager>(relaxed = true)
        val scheduler = mockk<AlertRepetitionScheduler>(relaxed = true)

        val vm = AlertsViewModel(
            authRepository = authRepo,
            eventRepository = eventRepo,
            acknowledgeMention = AcknowledgeMentionUseCase(eventRepo),
            snoozeMention = SnoozeMentionUseCase(eventRepo),
            resolveMention = ResolveMentionUseCase(eventRepo),
            dismissMention = DismissMentionUseCase(eventRepo),
            notificationManager = notifManager,
            repetitionScheduler = scheduler
        )
        vm.snooze("e1", minutes = 2)

        coVerify(exactly = 1) { eventRepo.updateEventStatus("e1", AlertStatus.SNOOZED, match { it != null && it > System.currentTimeMillis() }) }
        verify(exactly = 1) { scheduler.scheduleNextRepetition("e1", 120) }
        verify(exactly = 1) { notifManager.cancelAlertNotification("e1") }
    }

    @Test
    fun `AlertsViewModel resolve and dismiss cancel repetitions and notifications`() = runTest {
        val user = UserAccount("u1", "a@b.com")
        val authRepo = mockk<AuthRepository>()
        every { authRepo.currentUser } returns MutableStateFlow(user)

        val eventRepo = mockk<MentionEventRepository>()
        every { eventRepo.observeEvents("u1") } returns MutableStateFlow(emptyList())
        coEvery { eventRepo.updateEventStatus("e1", AlertStatus.RESOLVED, null) } returns AppResult.Success(Unit)
        coEvery { eventRepo.updateEventStatus("e2", AlertStatus.DISMISSED, null) } returns AppResult.Success(Unit)

        val notifManager = mockk<AlertNotificationManager>(relaxed = true)
        val scheduler = mockk<AlertRepetitionScheduler>(relaxed = true)

        val vm = AlertsViewModel(
            authRepository = authRepo,
            eventRepository = eventRepo,
            acknowledgeMention = AcknowledgeMentionUseCase(eventRepo),
            snoozeMention = SnoozeMentionUseCase(eventRepo),
            resolveMention = ResolveMentionUseCase(eventRepo),
            dismissMention = DismissMentionUseCase(eventRepo),
            notificationManager = notifManager,
            repetitionScheduler = scheduler
        )
        vm.resolve("e1")
        vm.dismiss("e2")

        coVerify(exactly = 1) { eventRepo.updateEventStatus("e1", AlertStatus.RESOLVED, null) }
        coVerify(exactly = 1) { eventRepo.updateEventStatus("e2", AlertStatus.DISMISSED, null) }
        verify(exactly = 1) { scheduler.cancelRepetitions("e1") }
        verify(exactly = 1) { scheduler.cancelRepetitions("e2") }
        verify(exactly = 1) { notifManager.cancelAlertNotification("e1") }
        verify(exactly = 1) { notifManager.cancelAlertNotification("e2") }
    }
}
