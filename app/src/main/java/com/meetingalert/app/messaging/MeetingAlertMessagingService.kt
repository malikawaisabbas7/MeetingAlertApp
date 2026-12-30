package com.meetingalert.app.messaging

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.mapper.toEntity
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.EventSource
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MentionEvent
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.DeviceRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

@AndroidEntryPoint
class MeetingAlertMessagingService : FirebaseMessagingService() {

    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var deviceRepository: DeviceRepository
    @Inject lateinit var eventRepository: MentionEventRepository
    @Inject lateinit var mentionEventDao: MentionEventDao
    @Inject lateinit var meetingSessionDao: MeetingSessionDao
    @Inject lateinit var firebaseAvailability: FirebaseAvailability
    @Inject lateinit var settingsRepository: AlertSettingsRepository
    @Inject lateinit var notificationManager: AlertNotificationManager
    @Inject lateinit var repetitionScheduler: AlertRepetitionScheduler

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Deprecated("Deprecated in FirebaseMessagingService")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        serviceScope.launch {
            val user = authRepository.currentUser.firstOrNull() ?: return@launch
            if (user.isLocalDevSession) return@launch
            deviceRepository.registerCurrentDevice(user.userId, token)
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data.isEmpty()) return

        serviceScope.launch {
            val currentUser = authRepository.currentUser.firstOrNull() ?: return@launch
            if (currentUser.isLocalDevSession) return@launch

            val payloadUserId = data["userId"]
            if (payloadUserId.isNullOrBlank() || payloadUserId != currentUser.userId) return@launch

            val eventId = data["eventId"]?.takeIf { it.isNotBlank() } ?: return@launch

            // Handle cross-device status sync (e.g. acknowledged or resolved from desktop/other device)
            if (data["type"] == "STATUS_UPDATE") {
                val newStatus = runCatching { AlertStatus.valueOf(data["status"].orEmpty()) }.getOrNull()
                if (newStatus != null) {
                    val existing = mentionEventDao.getByIdIncludingDeleted(eventId)
                    if (existing != null) {
                        mentionEventDao.upsert(existing.copy(status = newStatus.name))
                    }
                    if (!newStatus.requiresRepetition) {
                        repetitionScheduler.cancelRepetitions(eventId)
                        notificationManager.cancelAlertNotification(eventId)
                    }
                }
                return@launch
            }

            val sessionId = data["sessionId"]?.takeIf { it.isNotBlank() } ?: return@launch
            val profileId = data["profileId"]?.takeIf { it.isNotBlank() } ?: "default"
            val keyword = data["matchedKeyword"]?.takeIf { it.isNotBlank() } ?: return@launch

            // Deduplicate: do not re-notify if already handled or already alerting in Room
            val existing = mentionEventDao.getByIdIncludingDeleted(eventId)
            if (existing != null) {
                val existingStatus = runCatching { AlertStatus.valueOf(existing.status) }.getOrNull()
                if (existing.isDeleted || existingStatus == null || !existingStatus.requiresRepetition || existingStatus == AlertStatus.ALERTING) {
                    return@launch
                }
            }

            val priority = runCatching { AlertPriority.valueOf(data["priority"].orEmpty()) }
                .getOrDefault(AlertPriority.HIGH)
            val category = runCatching { EventCategory.valueOf(data["category"].orEmpty()) }
                .getOrDefault(EventCategory.GENERAL_MENTION)
            val platform = runCatching { MeetingPlatform.valueOf(data["platform"].orEmpty()) }
                .getOrDefault(MeetingPlatform.GOOGLE_MEET)
            val confidence = data["confidenceScore"]?.toIntOrNull()?.coerceIn(0, 100) ?: 85
            val syncRevision = data["syncRevision"]?.toLongOrNull() ?: 0L

            val event = MentionEvent(
                eventId = eventId,
                userId = currentUser.userId,
                sessionId = sessionId,
                profileId = profileId,
                platform = platform,
                matchedKeyword = keyword,
                category = category,
                priority = priority,
                confidenceScore = confidence,
                captionContext = data["captionContext"],
                detectedAtEpochMs = data["detectedAtEpochMs"]?.toLongOrNull() ?: System.currentTimeMillis(),
                status = AlertStatus.ALERTING,
                source = EventSource.FCM_PUSH
            )

            // Only insert into Room if parent MeetingSession already exists (FK safety without fake history)
            val parentSession = meetingSessionDao.getByIdIncludingDeleted(sessionId)
            if (parentSession != null) {
                mentionEventDao.upsert(event.toEntity(syncRevision = syncRevision))
            } else {
                // Attempt quick Firestore fetch of parent session if configured
                val fetched = runCatching {
                    firebaseAvailability.firestoreOrNull()
                        ?.collection("users")?.document(currentUser.userId)
                        ?.collection("meetingSessions")?.document(sessionId)
                        ?.get()?.await()
                }.getOrNull()
                if (fetched != null && fetched.exists()) {
                    // InboundSyncManager will also reconcile, but we avoid crashing on FK here
                }
            }

            val settings = settingsRepository.getSettings(currentUser.userId)
            notificationManager.showMentionAlert(event, settings, attempt = 1)
            repetitionScheduler.scheduleNextRepetition(event.eventId, settings.repeatIntervalSeconds)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
