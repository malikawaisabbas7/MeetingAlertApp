package com.meetingalert.app.data.sync

import android.util.Log
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.ListenerRegistration
import com.meetingalert.app.data.local.dao.AlertSettingsDao
import com.meetingalert.app.data.local.dao.DeviceDao
import com.meetingalert.app.data.local.dao.KeywordDao
import com.meetingalert.app.data.local.dao.MeetingProfileDao
import com.meetingalert.app.data.local.dao.MeetingSessionDao
import com.meetingalert.app.data.local.dao.MentionEventDao
import com.meetingalert.app.data.local.dao.PendingSyncDao
import com.meetingalert.app.data.local.dao.UserProfileDao
import com.meetingalert.app.data.local.datastore.UserPreferencesDataStore
import com.meetingalert.app.data.local.entity.AlertSettingsEntity
import com.meetingalert.app.data.local.entity.DeviceEntity
import com.meetingalert.app.data.local.entity.KeywordEntity
import com.meetingalert.app.data.local.entity.MeetingProfileEntity
import com.meetingalert.app.data.local.entity.MeetingSessionEntity
import com.meetingalert.app.data.local.entity.MentionEventEntity
import com.meetingalert.app.data.local.entity.UserProfileEntity
import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.domain.model.AlertPriority
import com.meetingalert.app.domain.model.AlertStatus
import com.meetingalert.app.domain.model.EventCategory
import com.meetingalert.app.domain.model.EventSource
import com.meetingalert.app.domain.model.KeywordCategory
import com.meetingalert.app.domain.model.MatchingMode
import com.meetingalert.app.domain.model.MeetingPlatform
import com.meetingalert.app.domain.model.MonitoringStatus
import com.meetingalert.app.notifications.AlertNotificationManager
import com.meetingalert.app.notifications.AlertRepetitionScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lifecycle-safe inbound Firestore synchronization manager.
 *
 * - Never writes to PendingSyncDao (prevents Firestore -> Room -> Firestore echo loops).
 * - Guards every callback with bound userId + generation counter to prevent cross-account leakage.
 * - Resolves foreign-key dependencies (MeetingSession -> MentionEvent, MeetingProfile -> Keyword)
 *   before inserting child rows into Room.
 */
@Singleton
class FirestoreInboundSyncManager @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val userProfileDao: UserProfileDao,
    private val meetingProfileDao: MeetingProfileDao,
    private val keywordDao: KeywordDao,
    private val meetingSessionDao: MeetingSessionDao,
    private val mentionEventDao: MentionEventDao,
    private val alertSettingsDao: AlertSettingsDao,
    private val deviceDao: DeviceDao,
    private val pendingSyncDao: PendingSyncDao,
    private val preferencesDataStore: UserPreferencesDataStore,
    private val notificationManager: AlertNotificationManager,
    private val repetitionScheduler: AlertRepetitionScheduler
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateMutex = Mutex()
    private val generation = AtomicLong(0L)

    @Volatile
    private var activeUserId: String? = null

    private val registrations = mutableListOf<ListenerRegistration>()
    private val keywordListeners = mutableMapOf<String, ListenerRegistration>()
    private val bufferedEventsBySession = mutableMapOf<String, MutableList<MentionEventEntity>>()
    private val bufferedKeywordsByProfile = mutableMapOf<String, MutableList<KeywordEntity>>()

    fun start(userId: String) {
        if (userId.isBlank() || userId.startsWith("local_")) return
        val authUid = firebaseAvailability.authOrNull()?.currentUser?.uid ?: return
        if (authUid != userId) return

        val db = firebaseAvailability.firestoreOrNull() ?: return

        synchronized(this) {
            if (activeUserId == userId && registrations.isNotEmpty()) {
                return
            }
            stopInternal()
            activeUserId = userId
            val currentGen = generation.incrementAndGet()
            val userDoc = db.collection("users").document(userId)

            registrations += userDoc.addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "UserProfile listener error: ${err.code}")
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists() || snap.metadata.hasPendingWrites()) return@addSnapshotListener
                scope.launch {
                    if (!isSessionStillValid(userId, currentGen)) return@launch
                    applyRemoteUserProfile(userId, snap)
                }
            }

            registrations += userDoc.collection("meetingProfiles").addSnapshotListener { snaps, err ->
                if (err != null) {
                    Log.w(TAG, "MeetingProfiles listener error: ${err.code}")
                    return@addSnapshotListener
                }
                if (snaps == null) return@addSnapshotListener
                scope.launch {
                    if (!isSessionStillValid(userId, currentGen)) return@launch
                    for (doc in snaps.documents) {
                        if (!doc.metadata.hasPendingWrites()) {
                            applyRemoteMeetingProfile(userId, currentGen, doc)
                        }
                    }
                    syncKeywordListeners(userId, currentGen, snaps.documents.map { it.id }.toSet())
                }
            }

            registrations += userDoc.collection("meetingSessions").addSnapshotListener { snaps, err ->
                if (err != null) {
                    Log.w(TAG, "MeetingSessions listener error: ${err.code}")
                    return@addSnapshotListener
                }
                if (snaps == null) return@addSnapshotListener
                scope.launch {
                    if (!isSessionStillValid(userId, currentGen)) return@launch
                    for (doc in snaps.documents) {
                        if (!doc.metadata.hasPendingWrites()) {
                            applyRemoteMeetingSession(userId, doc)
                        }
                    }
                }
            }

            registrations += userDoc.collection("mentionEvents").addSnapshotListener { snaps, err ->
                if (err != null) {
                    Log.w(TAG, "MentionEvents listener error: ${err.code}")
                    return@addSnapshotListener
                }
                if (snaps == null) return@addSnapshotListener
                scope.launch {
                    if (!isSessionStillValid(userId, currentGen)) return@launch
                    for (doc in snaps.documents) {
                        if (!doc.metadata.hasPendingWrites()) {
                            applyRemoteMentionEvent(userId, currentGen, doc)
                        }
                    }
                }
            }

            registrations += userDoc.collection("alertSettings").document("default").addSnapshotListener { snap, err ->
                if (err != null) {
                    Log.w(TAG, "AlertSettings listener error: ${err.code}")
                    return@addSnapshotListener
                }
                if (snap == null || !snap.exists() || snap.metadata.hasPendingWrites()) return@addSnapshotListener
                scope.launch {
                    if (!isSessionStillValid(userId, currentGen)) return@launch
                    applyRemoteAlertSettings(userId, snap)
                }
            }

            registrations += userDoc.collection("devices").addSnapshotListener { snaps, err ->
                if (err != null) {
                    Log.w(TAG, "Devices listener error: ${err.code}")
                    return@addSnapshotListener
                }
                if (snaps == null) return@addSnapshotListener
                scope.launch {
                    if (!isSessionStillValid(userId, currentGen)) return@launch
                    for (doc in snaps.documents) {
                        if (!doc.metadata.hasPendingWrites()) {
                            applyRemoteDevice(userId, doc)
                        }
                    }
                }
            }
        }
    }

    fun stop() {
        synchronized(this) {
            stopInternal()
        }
    }

    private fun stopInternal() {
        generation.incrementAndGet()
        activeUserId = null
        registrations.forEach { runCatching { it.remove() } }
        registrations.clear()
        keywordListeners.values.forEach { runCatching { it.remove() } }
        keywordListeners.clear()
        synchronized(bufferedEventsBySession) { bufferedEventsBySession.clear() }
        synchronized(bufferedKeywordsByProfile) { bufferedKeywordsByProfile.clear() }
    }

    private fun isSessionStillValid(expectedUserId: String, expectedGen: Long): Boolean {
        val authUid = firebaseAvailability.authOrNull()?.currentUser?.uid
        return activeUserId == expectedUserId &&
            generation.get() == expectedGen &&
            authUid == expectedUserId
    }

    private fun syncKeywordListeners(userId: String, expectedGen: Long, profileIds: Set<String>) {
        val db = firebaseAvailability.firestoreOrNull() ?: return
        synchronized(this) {
            if (!isSessionStillValid(userId, expectedGen)) return
            val removed = keywordListeners.keys - profileIds
            removed.forEach { pid ->
                keywordListeners.remove(pid)?.let { runCatching { it.remove() } }
            }
            profileIds.forEach { pid ->
                if (!keywordListeners.containsKey(pid)) {
                    val reg = db.collection("users").document(userId)
                        .collection("meetingProfiles").document(pid)
                        .collection("keywords")
                        .addSnapshotListener { snaps, err ->
                            if (err != null || snaps == null) return@addSnapshotListener
                            scope.launch {
                                if (!isSessionStillValid(userId, expectedGen)) return@launch
                                for (doc in snaps.documents) {
                                    if (!doc.metadata.hasPendingWrites()) {
                                        applyRemoteKeyword(userId, pid, doc)
                                    }
                                }
                            }
                        }
                    keywordListeners[pid] = reg
                }
            }
        }
    }

    private suspend fun applyRemoteUserProfile(userId: String, doc: DocumentSnapshot) = stateMutex.withLock {
        val docOwner = doc.getString("userId") ?: userId
        if (docOwner != userId) return@withLock

        val local = userProfileDao.getByUserId(userId)
        val pending = pendingSyncDao.findActiveByEntity(userId, "USER_PROFILE", userId)
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()

        val decision = if (local == null) {
            SyncConflictResolver.Resolution.APPLY_REMOTE
        } else {
            SyncConflictResolver.resolveEntity(
                localRevision = local.syncRevision,
                localServerUpdatedAtMs = local.serverUpdatedAtEpochMs,
                localIsDeleted = false,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = false,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
        }
        if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

        userProfileDao.upsert(
            UserProfileEntity(
                userId = userId,
                fullName = doc.getString("fullName").orEmpty(),
                preferredName = doc.getString("preferredName").orEmpty(),
                aliases = doc.stringList("aliases"),
                rollNumber = doc.getString("rollNumber").orEmpty(),
                employeeId = doc.getString("employeeId").orEmpty(),
                email = doc.getString("email").orEmpty(),
                updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: remoteServerMs,
                syncRevision = remoteRev,
                serverUpdatedAtEpochMs = remoteServerMs
            )
        )
        preferencesDataStore.setLastSyncTimestamp(System.currentTimeMillis())
    }

    private suspend fun applyRemoteMeetingProfile(
        userId: String,
        expectedGen: Long,
        doc: DocumentSnapshot
    ) = stateMutex.withLock {
        val docOwner = doc.getString("userId") ?: return@withLock
        if (docOwner != userId) return@withLock
        val profileId = doc.getString("profileId") ?: doc.id

        val local = meetingProfileDao.getByIdIncludingDeleted(profileId)
        val pending = pendingSyncDao.findActiveByEntity(userId, "MEETING_PROFILE", profileId)
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()
        val remoteDeleted = doc.getBoolean("isDeleted") ?: false

        val decision = if (local == null) {
            SyncConflictResolver.Resolution.APPLY_REMOTE
        } else {
            SyncConflictResolver.resolveEntity(
                localRevision = local.syncRevision,
                localServerUpdatedAtMs = local.serverUpdatedAtEpochMs,
                localIsDeleted = local.isDeleted,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = remoteDeleted,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
        }
        if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

        val isActive = !remoteDeleted && (doc.getBoolean("isActive") ?: false)
        if (isActive) {
            meetingProfileDao.clearActive(userId)
        }
        meetingProfileDao.upsert(
            MeetingProfileEntity(
                profileId = profileId,
                userId = userId,
                name = doc.getString("name") ?: local?.name ?: "Untitled Profile",
                description = doc.getString("description").orEmpty(),
                meetingTopic = doc.getString("meetingTopic").orEmpty(),
                participantName = doc.getString("participantName").orEmpty(),
                aliases = doc.stringList("aliases"),
                identifier = doc.getString("identifier").orEmpty(),
                expectedContribution = doc.getString("expectedContribution").orEmpty(),
                defaultPriority = doc.getString("defaultPriority") ?: AlertPriority.HIGH.name,
                isEnabled = doc.getBoolean("isEnabled") ?: true,
                isActive = isActive,
                createdAtEpochMs = doc.getLong("createdAtEpochMs") ?: System.currentTimeMillis(),
                updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: remoteServerMs,
                syncRevision = remoteRev,
                serverUpdatedAtEpochMs = remoteServerMs,
                isDeleted = remoteDeleted,
                deletedAtEpochMs = doc.getLong("deletedAtEpochMs")
            )
        )

        if (!remoteDeleted && isSessionStillValid(userId, expectedGen)) {
            val buffered = synchronized(bufferedKeywordsByProfile) {
                bufferedKeywordsByProfile.remove(profileId)
            }
            buffered?.forEach { kw ->
                keywordDao.upsert(kw)
            }
        }
    }

    private suspend fun applyRemoteKeyword(
        userId: String,
        profileId: String,
        doc: DocumentSnapshot
    ) = stateMutex.withLock {
        val keywordId = doc.getString("keywordId") ?: doc.id
        val docProfileId = doc.getString("profileId") ?: profileId
        val value = doc.getString("value") ?: return@withLock

        val local = keywordDao.getByIdIncludingDeleted(keywordId)
        val pending = pendingSyncDao.findActiveByEntity(userId, "KEYWORD", keywordId)
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()
        val remoteDeleted = doc.getBoolean("isDeleted") ?: false

        val decision = if (local == null) {
            SyncConflictResolver.Resolution.APPLY_REMOTE
        } else {
            SyncConflictResolver.resolveEntity(
                localRevision = local.syncRevision,
                localServerUpdatedAtMs = local.serverUpdatedAtEpochMs,
                localIsDeleted = local.isDeleted,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = remoteDeleted,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
        }
        if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

        val entity = KeywordEntity(
            keywordId = keywordId,
            profileId = docProfileId,
            value = value,
            category = doc.getString("category") ?: KeywordCategory.CUSTOM.name,
            matchingMode = doc.getString("matchingMode") ?: MatchingMode.CASE_INSENSITIVE.name,
            priority = doc.getString("priority") ?: AlertPriority.MEDIUM.name,
            isEnabled = doc.getBoolean("isEnabled") ?: true,
            createdAtEpochMs = doc.getLong("createdAtEpochMs") ?: System.currentTimeMillis(),
            updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: remoteServerMs,
            syncRevision = remoteRev,
            serverUpdatedAtEpochMs = remoteServerMs,
            isDeleted = remoteDeleted,
            deletedAtEpochMs = doc.getLong("deletedAtEpochMs")
        )

        val parentProfile = meetingProfileDao.getByIdIncludingDeleted(docProfileId)
        if (parentProfile == null) {
            synchronized(bufferedKeywordsByProfile) {
                bufferedKeywordsByProfile.getOrPut(docProfileId) { mutableListOf() }.add(entity)
            }
            return@withLock
        }

        keywordDao.upsert(entity)
    }

    private suspend fun applyRemoteMeetingSession(userId: String, doc: DocumentSnapshot) = stateMutex.withLock {
        val docOwner = doc.getString("userId") ?: return@withLock
        if (docOwner != userId) return@withLock
        val sessionId = doc.getString("sessionId") ?: doc.id

        val local = meetingSessionDao.getByIdIncludingDeleted(sessionId)
        val pending = pendingSyncDao.findActiveByEntity(userId, "MEETING_SESSION", sessionId)
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()
        val remoteDeleted = doc.getBoolean("isDeleted") ?: false

        val decision = if (local == null) {
            SyncConflictResolver.Resolution.APPLY_REMOTE
        } else {
            SyncConflictResolver.resolveEntity(
                localRevision = local.syncRevision,
                localServerUpdatedAtMs = local.serverUpdatedAtEpochMs,
                localIsDeleted = local.isDeleted,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = remoteDeleted,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
        }
        if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

        meetingSessionDao.upsert(
            MeetingSessionEntity(
                sessionId = sessionId,
                userId = userId,
                profileId = doc.getString("profileId").orEmpty(),
                profileName = doc.getString("profileName").orEmpty(),
                meetingTitle = doc.getString("meetingTitle") ?: "Meeting Session",
                platform = doc.getString("platform") ?: MeetingPlatform.GOOGLE_MEET.name,
                startedAtEpochMs = doc.getLong("startedAtEpochMs") ?: System.currentTimeMillis(),
                endedAtEpochMs = doc.getLong("endedAtEpochMs"),
                monitoringHealth = doc.getString("monitoringHealth") ?: MonitoringStatus.MONITORING_ACTIVE.name,
                mentionCount = (doc.getLong("mentionCount") ?: 0L).toInt(),
                acknowledgedCount = (doc.getLong("acknowledgedCount") ?: 0L).toInt(),
                resolvedCount = (doc.getLong("resolvedCount") ?: 0L).toInt(),
                updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: remoteServerMs,
                syncRevision = remoteRev,
                serverUpdatedAtEpochMs = remoteServerMs,
                isDeleted = remoteDeleted,
                deletedAtEpochMs = doc.getLong("deletedAtEpochMs")
            )
        )

        if (!remoteDeleted) {
            val buffered = synchronized(bufferedEventsBySession) {
                bufferedEventsBySession.remove(sessionId)
            }
            buffered?.forEach { ev ->
                mentionEventDao.upsert(ev)
            }
        }
    }

    private suspend fun applyRemoteMentionEvent(
        userId: String,
        expectedGen: Long,
        doc: DocumentSnapshot
    ) {
        val docOwner = doc.getString("userId") ?: return
        if (docOwner != userId) return
        val eventId = doc.getString("eventId") ?: doc.id
        val sessionId = doc.getString("sessionId")?.takeIf { it.isNotBlank() } ?: return
        val matchedKeyword = doc.getString("matchedKeyword")?.takeIf { it.isNotBlank() } ?: return
        val schemaVersion = (doc.getLong("schemaVersion") ?: 1L).toInt()
        if (schemaVersion > 1) {
            Log.w(TAG, "Skipping unsupported schemaVersion=$schemaVersion for event=$eventId")
            return
        }

        val remoteStatus = runCatching {
            AlertStatus.valueOf(doc.getString("status") ?: AlertStatus.DETECTED.name)
        }.getOrDefault(AlertStatus.DETECTED)
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()
        val remoteDeleted = doc.getBoolean("isDeleted") ?: false

        // Ensure parent MeetingSession exists BEFORE acquiring stateMutex or inserting MentionEventEntity
        var parentSession = meetingSessionDao.getByIdIncludingDeleted(sessionId)
        if (parentSession == null && !remoteDeleted) {
            val fetchedSession = runCatching {
                firebaseAvailability.firestoreOrNull()
                    ?.collection("users")?.document(userId)
                    ?.collection("meetingSessions")?.document(sessionId)
                    ?.get()?.await()
            }.getOrNull()
            if (fetchedSession != null && fetchedSession.exists() && isSessionStillValid(userId, expectedGen)) {
                applyRemoteMeetingSession(userId, fetchedSession)
                parentSession = meetingSessionDao.getByIdIncludingDeleted(sessionId)
            }
        }

        val entity = MentionEventEntity(
            eventId = eventId,
            userId = userId,
            sessionId = sessionId,
            profileId = doc.getString("profileId").orEmpty(),
            platform = doc.getString("platform") ?: MeetingPlatform.GOOGLE_MEET.name,
            matchedKeyword = matchedKeyword,
            category = doc.getString("category") ?: EventCategory.GENERAL_MENTION.name,
            priority = doc.getString("priority") ?: AlertPriority.MEDIUM.name,
            confidenceScore = (doc.getLong("confidenceScore") ?: 80L).toInt().coerceIn(0, 100),
            captionContext = doc.getString("captionContext"),
            detectedAtEpochMs = doc.getLong("detectedAtEpochMs") ?: System.currentTimeMillis(),
            status = remoteStatus.name,
            acknowledgedAtEpochMs = doc.getLong("acknowledgedAtEpochMs"),
            resolvedAtEpochMs = doc.getLong("resolvedAtEpochMs"),
            snoozedUntilEpochMs = doc.getLong("snoozedUntilEpochMs"),
            repetitionCount = (doc.getLong("repetitionCount") ?: 0L).toInt(),
            source = doc.getString("source") ?: EventSource.CHROME_EXTENSION.name,
            schemaVersion = schemaVersion,
            syncRevision = remoteRev,
            serverUpdatedAtEpochMs = remoteServerMs,
            isDeleted = remoteDeleted,
            deletedAtEpochMs = doc.getLong("deletedAtEpochMs")
        )

        if (parentSession == null) {
            if (!remoteDeleted) {
                synchronized(bufferedEventsBySession) {
                    bufferedEventsBySession.getOrPut(sessionId) { mutableListOf() }.add(entity)
                }
            }
            return
        }

        stateMutex.withLock {
            if (!isSessionStillValid(userId, expectedGen)) return@withLock
            val local = mentionEventDao.getByIdIncludingDeleted(eventId)
            val pending = pendingSyncDao.findActiveByEntity(userId, "MENTION_EVENT", eventId)
            val localStatus = local?.let { runCatching { AlertStatus.valueOf(it.status) }.getOrNull() }

            val decision = SyncConflictResolver.resolveMentionEvent(
                localStatus = localStatus,
                localRevision = local?.syncRevision ?: 0L,
                localServerUpdatedAtMs = local?.serverUpdatedAtEpochMs ?: 0L,
                localIsDeleted = local?.isDeleted ?: false,
                remoteStatus = remoteStatus,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = remoteDeleted,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
            if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

            mentionEventDao.upsert(entity)
            if (remoteDeleted || !remoteStatus.requiresRepetition) {
                repetitionScheduler.cancelRepetitions(eventId)
                notificationManager.cancelAlertNotification(eventId)
            }
        }
    }

    private suspend fun applyRemoteAlertSettings(userId: String, doc: DocumentSnapshot) = stateMutex.withLock {
        val docOwner = doc.getString("userId") ?: userId
        if (docOwner != userId) return@withLock

        val local = alertSettingsDao.getByUserId(userId)
        val pending = pendingSyncDao.findActiveByEntity(userId, "ALERT_SETTINGS", "default")
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()

        val decision = if (local == null) {
            SyncConflictResolver.Resolution.APPLY_REMOTE
        } else {
            SyncConflictResolver.resolveEntity(
                localRevision = local.syncRevision,
                localServerUpdatedAtMs = local.serverUpdatedAtEpochMs,
                localIsDeleted = false,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = false,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
        }
        if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

        alertSettingsDao.upsert(
            AlertSettingsEntity(
                userId = userId,
                soundEnabled = doc.getBoolean("soundEnabled") ?: true,
                vibrationEnabled = doc.getBoolean("vibrationEnabled") ?: true,
                repeatIntervalSeconds = (doc.getLong("repeatIntervalSeconds") ?: 30L).toInt(),
                maxRepetitions = (doc.getLong("maxRepetitions") ?: 5L).toInt(),
                escalationEnabled = doc.getBoolean("escalationEnabled") ?: true,
                quietHoursEnabled = doc.getBoolean("quietHoursEnabled") ?: false,
                quietHoursStartMinutes = (doc.getLong("quietHoursStartMinutes") ?: (22 * 60).toLong()).toInt(),
                quietHoursEndMinutes = (doc.getLong("quietHoursEndMinutes") ?: (7 * 60).toLong()).toInt(),
                retainCaptionContext = doc.getBoolean("retainCaptionContext") ?: true,
                dataRetentionDays = (doc.getLong("dataRetentionDays") ?: 30L).toInt(),
                updatedAtEpochMs = doc.getLong("updatedAtEpochMs") ?: remoteServerMs,
                syncRevision = remoteRev,
                serverUpdatedAtEpochMs = remoteServerMs
            )
        )
    }

    private suspend fun applyRemoteDevice(userId: String, doc: DocumentSnapshot) = stateMutex.withLock {
        val docOwner = doc.getString("userId") ?: return@withLock
        if (docOwner != userId) return@withLock
        val deviceId = doc.getString("deviceId") ?: doc.id

        val local = deviceDao.getByIdIncludingDeleted(deviceId)
        val pending = pendingSyncDao.findActiveByEntity(userId, "DEVICE", deviceId)
        val remoteRev = doc.getLong("syncRevision") ?: 0L
        val remoteServerMs = doc.serverTimestampMs()
        val remoteDeleted = doc.getBoolean("isDeleted") ?: false

        val decision = if (local == null) {
            SyncConflictResolver.Resolution.APPLY_REMOTE
        } else {
            SyncConflictResolver.resolveEntity(
                localRevision = local.syncRevision,
                localServerUpdatedAtMs = local.serverUpdatedAtEpochMs,
                localIsDeleted = local.isDeleted,
                remoteRevision = remoteRev,
                remoteServerUpdatedAtMs = remoteServerMs,
                remoteIsDeleted = remoteDeleted,
                hasPendingLocalWrite = pending != null,
                pendingOperation = pending?.operation
            )
        }
        if (decision != SyncConflictResolver.Resolution.APPLY_REMOTE) return@withLock

        deviceDao.upsert(
            DeviceEntity(
                deviceId = deviceId,
                userId = userId,
                deviceName = doc.getString("deviceName") ?: "Unknown Device",
                deviceType = doc.getString("deviceType") ?: "UNKNOWN",
                fcmToken = doc.getString("fcmToken"),
                lastActiveEpochMs = doc.getLong("lastActiveEpochMs") ?: remoteServerMs,
                isCurrentDevice = local?.isCurrentDevice ?: false,
                isActiveSession = doc.getBoolean("isActiveSession") ?: true,
                syncRevision = remoteRev,
                serverUpdatedAtEpochMs = remoteServerMs,
                isDeleted = remoteDeleted,
                deletedAtEpochMs = doc.getLong("deletedAtEpochMs")
            )
        )
    }

    private fun DocumentSnapshot.serverTimestampMs(): Long {
        val ts = get("serverUpdatedAt") as? Timestamp
        return ts?.toDate()?.time ?: getLong("updatedAtEpochMs") ?: 0L
    }

    private fun DocumentSnapshot.stringList(field: String): List<String> {
        val raw = get(field) as? List<*> ?: return emptyList()
        return raw.mapNotNull { it as? String }
    }

    companion object {
        private const val TAG = "FirestoreInboundSync"
    }
}
