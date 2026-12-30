package com.meetingalert.app.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.meetingalert.app.domain.model.AlertSettings
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AlertRepetitionScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun scheduleNextRepetition(eventId: String, delaySeconds: Int) {
        val workData = Data.Builder()
            .putString(KEY_EVENT_ID, eventId)
            .build()
        val request = OneTimeWorkRequestBuilder<AlertRepetitionWorker>()
            .setInitialDelay(delaySeconds.coerceAtLeast(10).toLong(), TimeUnit.SECONDS)
            .setInputData(workData)
            .addTag(workTag(eventId))
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(eventId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelRepetitions(eventId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName(eventId))
    }

    private fun uniqueWorkName(eventId: String) = "alert_repeat_$eventId"
    private fun workTag(eventId: String) = "alert_tag_$eventId"

    companion object {
        const val KEY_EVENT_ID = "event_id"
    }
}

@HiltWorker
class AlertRepetitionWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val eventRepository: MentionEventRepository,
    private val settingsRepository: AlertSettingsRepository,
    private val notificationManager: AlertNotificationManager,
    private val scheduler: AlertRepetitionScheduler
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString(AlertRepetitionScheduler.KEY_EVENT_ID) ?: return Result.success()
        val event = eventRepository.getEvent(eventId) ?: return Result.success()

        if (event.status == AlertStatus.SNOOZED) {
            val snoozedUntil = event.snoozedUntilEpochMs ?: 0L
            if (System.currentTimeMillis() < snoozedUntil) {
                val remainingSec = ((snoozedUntil - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(10)
                scheduler.scheduleNextRepetition(eventId, remainingSec)
                return Result.success()
            }
        } else if (!event.status.requiresRepetition) {
            return Result.success()
        }

        val settings: AlertSettings = settingsRepository.getSettings(event.userId)
        if (event.repetitionCount >= settings.maxRepetitions) {
            eventRepository.updateEventStatus(eventId, AlertStatus.EXPIRED)
            return Result.success()
        }

        val nextAttempt = event.repetitionCount + 1
        eventRepository.incrementRepetitionCount(eventId)
        notificationManager.showMentionAlert(event, settings, attempt = nextAttempt)

        if (nextAttempt < settings.maxRepetitions) {
            val nextDelay = if (settings.escalationEnabled && nextAttempt >= 2) {
                settings.repeatIntervalSeconds * 2
            } else {
                settings.repeatIntervalSeconds
            }
            scheduler.scheduleNextRepetition(eventId, nextDelay)
        }
        return Result.success()
    }
}
