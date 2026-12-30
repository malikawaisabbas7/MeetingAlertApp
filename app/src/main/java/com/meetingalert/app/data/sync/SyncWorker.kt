package com.meetingalert.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.datastore.UserPreferencesDataStore
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.data.remote.firebase.FirestoreSyncRemoteDataSource
import com.meetingalert.app.data.remote.firebase.SyncPushResult
import com.meetingalert.app.domain.repository.AuthRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.firstOrNull

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val pendingSyncDao: PendingSyncDao,
    private val remoteDataSource: FirestoreSyncRemoteDataSource,
    private val firebaseAvailability: FirebaseAvailability,
    private val authRepository: AuthRepository,
    private val preferencesDataStore: UserPreferencesDataStore
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        if (!firebaseAvailability.isConfigured) {
            return Result.success()
        }

        val currentUser = authRepository.currentUser.firstOrNull()
        if (currentUser == null || currentUser.isLocalDevSession) {
            return Result.success()
        }

        val firebaseUid = firebaseAvailability.authOrNull()?.currentUser?.uid
        if (firebaseUid.isNullOrBlank() || firebaseUid != currentUser.userId) {
            return Result.success()
        }

        val pending = pendingSyncDao.getSyncablePendingForUser(firebaseUid)
        if (pending.isEmpty()) return Result.success()

        var shouldRetry = false
        var anySynced = false

        for (item in pending) {
            if (item.userId != firebaseUid || item.userId.startsWith("local_")) continue

            val now = System.currentTimeMillis()
            when (
                val outcome = remoteDataSource.pushPendingRecord(
                    userId = item.userId,
                    entityType = item.entityType,
                    entityId = item.entityId,
                    operation = item.operation,
                    payloadJson = item.payloadJson
                )
            ) {
                is SyncPushResult.Success -> {
                    pendingSyncDao.deleteById(item.syncId)
                    anySynced = true
                }
                is SyncPushResult.TransientFailure -> {
                    pendingSyncDao.markFailure(
                        syncId = item.syncId,
                        status = "RETRYING",
                        errorCode = outcome.code,
                        errorMessage = outcome.message,
                        now = now
                    )
                    shouldRetry = true
                }
                is SyncPushResult.AuthFailure -> {
                    // Preserve record for when Firebase authentication is restored.
                    pendingSyncDao.markFailure(
                        syncId = item.syncId,
                        status = "PENDING",
                        errorCode = "UNAUTHENTICATED",
                        errorMessage = outcome.message,
                        now = now
                    )
                }
                is SyncPushResult.PermissionFailure -> {
                    val nextStatus = if (item.retryCount + 1 >= MAX_PERMISSION_RETRIES) {
                        "QUARANTINED"
                    } else {
                        shouldRetry = true
                        "RETRYING"
                    }
                    pendingSyncDao.markFailure(
                        syncId = item.syncId,
                        status = nextStatus,
                        errorCode = "PERMISSION_DENIED",
                        errorMessage = outcome.message,
                        now = now
                    )
                }
                is SyncPushResult.MalformedPayload -> {
                    // Quarantine permanently invalid payloads so they never block valid records or get silently dropped.
                    pendingSyncDao.markFailure(
                        syncId = item.syncId,
                        status = "QUARANTINED",
                        errorCode = "MALFORMED_PAYLOAD",
                        errorMessage = outcome.message,
                        now = now
                    )
                }
            }
        }

        if (anySynced) {
            preferencesDataStore.setLastSyncTimestamp(System.currentTimeMillis())
        }

        return if (shouldRetry) Result.retry() else Result.success()
    }

    companion object {
        private const val MAX_PERMISSION_RETRIES = 3
        private const val UNIQUE_WORK_NAME = "meeting_alert_sync"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
