package com.meetingalert.app.data.sync

import com.meetingalert.app.data.remote.firebase.FirebaseAvailability
import com.meetingalert.app.domain.model.AlertStatus
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test

class InboundSyncAndConflictTest {

    @Test
    fun `stale remote snapshot does not overwrite newer local revision`() {
        val res = SyncConflictResolver.resolveEntity(
            localRevision = 5L,
            localServerUpdatedAtMs = 2000L,
            localIsDeleted = false,
            remoteRevision = 3L,
            remoteServerUpdatedAtMs = 5000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.KEEP_LOCAL, res)
    }

    @Test
    fun `newer remote revision overwrites older local revision when no pending write`() {
        val res = SyncConflictResolver.resolveEntity(
            localRevision = 2L,
            localServerUpdatedAtMs = 1000L,
            localIsDeleted = false,
            remoteRevision = 4L,
            remoteServerUpdatedAtMs = 2000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.APPLY_REMOTE, res)
    }

    @Test
    fun `pending local DELETE blocks stale remote upsert resurrection`() {
        val res = SyncConflictResolver.resolveEntity(
            localRevision = 1L,
            localServerUpdatedAtMs = 1000L,
            localIsDeleted = true,
            remoteRevision = 99L,
            remoteServerUpdatedAtMs = 9999L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = true,
            pendingOperation = "DELETE"
        )
        assertEquals(SyncConflictResolver.Resolution.KEEP_LOCAL, res)
    }

    @Test
    fun `local tombstone blocks stale remote non-deleted snapshot`() {
        val res = SyncConflictResolver.resolveEntity(
            localRevision = 3L,
            localServerUpdatedAtMs = 3000L,
            localIsDeleted = true,
            remoteRevision = 3L,
            remoteServerUpdatedAtMs = 9000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.KEEP_LOCAL, res)
    }

    @Test
    fun `remote soft-delete applies when at least as recent as local`() {
        val res = SyncConflictResolver.resolveEntity(
            localRevision = 2L,
            localServerUpdatedAtMs = 2000L,
            localIsDeleted = false,
            remoteRevision = 2L,
            remoteServerUpdatedAtMs = 2500L,
            remoteIsDeleted = true,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.APPLY_REMOTE, res)
    }

    @Test
    fun `monotonic AlertStatus prevents stale ALERTING from reverting ACKNOWLEDGED or RESOLVED`() {
        val ackRes = SyncConflictResolver.resolveMentionEvent(
            localStatus = AlertStatus.ACKNOWLEDGED,
            localRevision = 1L,
            localServerUpdatedAtMs = 1000L,
            localIsDeleted = false,
            remoteStatus = AlertStatus.ALERTING,
            remoteRevision = 10L,
            remoteServerUpdatedAtMs = 9000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.KEEP_LOCAL, ackRes)

        val resolvedFromRemote = SyncConflictResolver.resolveMentionEvent(
            localStatus = AlertStatus.ACKNOWLEDGED,
            localRevision = 1L,
            localServerUpdatedAtMs = 1000L,
            localIsDeleted = false,
            remoteStatus = AlertStatus.RESOLVED,
            remoteRevision = 1L,
            remoteServerUpdatedAtMs = 2000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.APPLY_REMOTE, resolvedFromRemote)
    }

    @Test
    fun `SNOOZED can transition back to ALERTING when remote revision is newer`() {
        val res = SyncConflictResolver.resolveMentionEvent(
            localStatus = AlertStatus.SNOOZED,
            localRevision = 2L,
            localServerUpdatedAtMs = 1000L,
            localIsDeleted = false,
            remoteStatus = AlertStatus.ALERTING,
            remoteRevision = 3L,
            remoteServerUpdatedAtMs = 2000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.APPLY_REMOTE, res)
    }

    @Test
    fun `conflicting terminal states resolve deterministically`() {
        val res = SyncConflictResolver.resolveMentionEvent(
            localStatus = AlertStatus.DISMISSED,
            localRevision = 2L,
            localServerUpdatedAtMs = 2000L,
            localIsDeleted = false,
            remoteStatus = AlertStatus.RESOLVED,
            remoteRevision = 2L,
            remoteServerUpdatedAtMs = 2000L,
            remoteIsDeleted = false,
            hasPendingLocalWrite = false
        )
        assertEquals(SyncConflictResolver.Resolution.APPLY_REMOTE, res)
    }

    @Test
    fun `FirestoreInboundSyncManager ignores local dev and UID mismatch without touching Firestore`() {
        val firebaseAvailability = mockk<FirebaseAvailability>(relaxed = true)
        every { firebaseAvailability.authOrNull() } returns null

        val manager = FirestoreInboundSyncManager(
            firebaseAvailability = firebaseAvailability,
            userProfileDao = mockk(relaxed = true),
            meetingProfileDao = mockk(relaxed = true),
            keywordDao = mockk(relaxed = true),
            meetingSessionDao = mockk(relaxed = true),
            mentionEventDao = mockk(relaxed = true),
            alertSettingsDao = mockk(relaxed = true),
            deviceDao = mockk(relaxed = true),
            pendingSyncDao = mockk(relaxed = true),
            preferencesDataStore = mockk(relaxed = true),
            notificationManager = mockk(relaxed = true),
            repetitionScheduler = mockk(relaxed = true)
        )

        manager.start("local_12345")
        verify(exactly = 0) { firebaseAvailability.firestoreOrNull() }

        manager.start("uid_1")
        verify(exactly = 0) { firebaseAvailability.firestoreOrNull() }
    }
}
