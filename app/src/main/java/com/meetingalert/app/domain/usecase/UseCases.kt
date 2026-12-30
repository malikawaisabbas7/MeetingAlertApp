package com.meetingalert.app.domain.usecase

import com.meetingalert.app.core.common.AppResult
import com.meetingalert.app.domain.detection.CaptionDetectionEngine
import com.meetingalert.app.domain.detection.DetectionOutcome
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.Keyword
import com.meetingalert.app.domain.repository.MeetingProfileRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import javax.inject.Inject

class EvaluateCaptionUseCase @Inject constructor(
    private val detectionEngine: CaptionDetectionEngine
) {
    operator fun invoke(
        caption: String,
        keywords: List<Keyword>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DetectionOutcome> = detectionEngine.evaluate(caption, keywords, nowMillis)
}

class AcknowledgeMentionUseCase @Inject constructor(
    private val eventRepository: MentionEventRepository
) {
    suspend operator fun invoke(eventId: String): AppResult<Unit> =
        eventRepository.updateEventStatus(eventId, AlertStatus.ACKNOWLEDGED)
}

class SnoozeMentionUseCase @Inject constructor(
    private val eventRepository: MentionEventRepository
) {
    suspend operator fun invoke(eventId: String, snoozeMinutes: Int = 2): AppResult<Unit> {
        val until = System.currentTimeMillis() + snoozeMinutes * 60_000L
        return eventRepository.updateEventStatus(eventId, AlertStatus.SNOOZED, until)
    }
}

class ResolveMentionUseCase @Inject constructor(
    private val eventRepository: MentionEventRepository
) {
    suspend operator fun invoke(eventId: String): AppResult<Unit> =
        eventRepository.updateEventStatus(eventId, AlertStatus.RESOLVED)
}

class DismissMentionUseCase @Inject constructor(
    private val eventRepository: MentionEventRepository
) {
    suspend operator fun invoke(eventId: String): AppResult<Unit> =
        eventRepository.updateEventStatus(eventId, AlertStatus.DISMISSED)
}

class ActivateMeetingProfileUseCase @Inject constructor(
    private val meetingProfileRepository: MeetingProfileRepository
) {
    suspend operator fun invoke(userId: String, profileId: String): AppResult<Unit> =
        meetingProfileRepository.setActiveProfile(userId, profileId)
}
