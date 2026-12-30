package com.meetingalert.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.domain.repository.AlertSettingsRepository
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MeetingSessionRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.firstOrNull
import java.util.concurrent.TimeUnit

@HiltWorker
class DataRetentionWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val authRepository: AuthRepository,
    private val settingsRepository: AlertSettingsRepository,
    private val sessionRepository: MeetingSessionRepository,
    private val eventRepository: MentionEventRepository,
    private val meetingProfileDao: MeetingProfileDao,
    private val keywordDao: KeywordDao
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val user = authRepository.currentUser.firstOrNull() ?: return Result.success()
        val settings = settingsRepository.getSettings(user.userId)
        val retentionDays = settings.dataRetentionDays.coerceAtLeast(1)
        val cutoffEpochMs = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays.toLong())

        eventRepository.deleteExpiredEvents(cutoffEpochMs)
        sessionRepository.deleteExpiredSessions(cutoffEpochMs)
        // Purge soft-delete tombstones older than retention window
        val tombstoneCutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30L)
        keywordDao.purgeTombstonesOlderThan(tombstoneCutoff)
        meetingProfileDao.purgeTombstonesOlderThan(tombstoneCutoff)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "meeting_alert_data_retention"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<DataRetentionWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
