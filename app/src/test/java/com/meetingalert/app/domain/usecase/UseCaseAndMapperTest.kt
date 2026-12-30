package com.meetingalert.app.domain.usecase

import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.data.mapper.toDomain
import com.meetingalert.app.data.mapper.toEntity
import com.meetingalert.app.domain.detection.CaptionDetectionEngine
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.EventSource
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.repository.MentionEventRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UseCaseAndMapperTest {

    @Test
    fun `EvaluateCaptionUseCase delegates to CaptionDetectionEngine`() {
        val useCase = EvaluateCaptionUseCase(CaptionDetectionEngine())
        val keywords = listOf(
            Keyword("k1", "p1", "12345", KeywordCategory.IDENTIFIER, MatchingMode.EXACT, AlertPriority.HIGH)
        )
        val outcomes = useCase("Roll number 12345 please explain", keywords, nowMillis = 2_000L)
        assertEquals(1, outcomes.size)
        assertEquals(AlertPriority.CRITICAL, outcomes.first().priority)
    }

    @Test
    fun `AcknowledgeMentionUseCase updates event status to ACKNOWLEDGED`() = runTest {
        val repo = mockk<MentionEventRepository>()
        coEvery { repo.updateEventStatus("evt_1", AlertStatus.ACKNOWLEDGED, null) } returns AppResult.Success(Unit)

        val useCase = AcknowledgeMentionUseCase(repo)
        val result = useCase("evt_1")

        assertTrue(result is AppResult.Success)
        coVerify(exactly = 1) { repo.updateEventStatus("evt_1", AlertStatus.ACKNOWLEDGED, null) }
    }

    @Test
    fun `MentionEvent entity round-trip preserves all fields`() {
        val event = MentionEvent(
            eventId = "evt_99",
            userId = "user_1",
            sessionId = "ses_1",
            profileId = "prof_1",
            platform = MeetingPlatform.GOOGLE_MEET,
            matchedKeyword = "Awais",
            category = EventCategory.DIRECT_REQUEST,
            priority = AlertPriority.CRITICAL,
            confidenceScore = 95,
            captionContext = "Awais, please explain your project.",
            detectedAtEpochMs = 1700000000000L,
            status = AlertStatus.ALERTING,
            source = EventSource.CHROME_EXTENSION
        )
        val roundTripped = event.toEntity().toDomain()
        assertEquals(event, roundTripped)
    }
}
