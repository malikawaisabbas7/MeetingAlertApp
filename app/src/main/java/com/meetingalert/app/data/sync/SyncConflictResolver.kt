package com.meetingalert.app.data.sync

import com.meetingalert.app.domain.model.AlertStatus

/**
 * Deterministic conflict resolution rules for inbound Firestore synchronization.
 * Separates valid AlertStatus lifecycle transitions from revision ordering.
 */
object SyncConflictResolver {

    enum class Resolution {
        APPLY_REMOTE,
        KEEP_LOCAL
    }

    fun resolveEntity(
        localRevision: Long,
        localServerUpdatedAtMs: Long,
        localIsDeleted: Boolean,
        remoteRevision: Long,
        remoteServerUpdatedAtMs: Long,
        remoteIsDeleted: Boolean,
        hasPendingLocalWrite: Boolean,
        pendingOperation: String? = null
    ): Resolution {
        if (hasPendingLocalWrite && pendingOperation == "DELETE" && !remoteIsDeleted) {
            return Resolution.KEEP_LOCAL
        }

        if (localIsDeleted && !remoteIsDeleted) {
            return if (remoteRevision > localRevision) Resolution.APPLY_REMOTE else Resolution.KEEP_LOCAL
        }

        if (hasPendingLocalWrite) {
            val remoteStrictlyNewer = remoteRevision > localRevision ||
                (remoteRevision == localRevision && remoteServerUpdatedAtMs > localServerUpdatedAtMs)
            return if (remoteStrictlyNewer) Resolution.APPLY_REMOTE else Resolution.KEEP_LOCAL
        }

        if (remoteIsDeleted && !localIsDeleted) {
            val remoteAtLeastAsRecent = remoteRevision > localRevision ||
                (remoteRevision == localRevision && remoteServerUpdatedAtMs >= localServerUpdatedAtMs)
            return if (remoteAtLeastAsRecent) Resolution.APPLY_REMOTE else Resolution.KEEP_LOCAL
        }

        if (remoteRevision > localRevision) return Resolution.APPLY_REMOTE
        if (remoteRevision < localRevision) return Resolution.KEEP_LOCAL

        return if (remoteServerUpdatedAtMs > localServerUpdatedAtMs) {
            Resolution.APPLY_REMOTE
        } else {
            Resolution.KEEP_LOCAL
        }
    }

    fun resolveMentionEvent(
        localStatus: AlertStatus?,
        localRevision: Long,
        localServerUpdatedAtMs: Long,
        localIsDeleted: Boolean,
        remoteStatus: AlertStatus,
        remoteRevision: Long,
        remoteServerUpdatedAtMs: Long,
        remoteIsDeleted: Boolean,
        hasPendingLocalWrite: Boolean,
        pendingOperation: String? = null
    ): Resolution {
        if (localStatus == null) return Resolution.APPLY_REMOTE

        if (hasPendingLocalWrite && pendingOperation == "DELETE" && !remoteIsDeleted) {
            return Resolution.KEEP_LOCAL
        }

        if (remoteIsDeleted) {
            return resolveEntity(
                localRevision, localServerUpdatedAtMs, localIsDeleted,
                remoteRevision, remoteServerUpdatedAtMs, true,
                hasPendingLocalWrite, pendingOperation
            )
        }

        val localTerminal = isTerminal(localStatus)
        val remoteTerminal = isTerminal(remoteStatus)

        // 1. Terminal states (RESOLVED, DISMISSED, EXPIRED) are never reverted by non-terminal states.
        if (localTerminal && !remoteTerminal) return Resolution.KEEP_LOCAL
        if (!localTerminal && remoteTerminal) return Resolution.APPLY_REMOTE

        // 2. Conflicting terminal states: resolve by revision, server timestamp, then deterministic tie-breaker.
        if (localTerminal && remoteTerminal && localStatus != remoteStatus) {
            if (remoteRevision != localRevision) {
                return if (remoteRevision > localRevision) Resolution.APPLY_REMOTE else Resolution.KEEP_LOCAL
            }
            if (remoteServerUpdatedAtMs != localServerUpdatedAtMs) {
                return if (remoteServerUpdatedAtMs > localServerUpdatedAtMs) Resolution.APPLY_REMOTE else Resolution.KEEP_LOCAL
            }
            return if (terminalTieBreaker(remoteStatus) > terminalTieBreaker(localStatus)) {
                Resolution.APPLY_REMOTE
            } else {
                Resolution.KEEP_LOCAL
            }
        }

        // 3. ACKNOWLEDGED cannot revert to DETECTED, ALERTING, or SNOOZED.
        if (localStatus == AlertStatus.ACKNOWLEDGED &&
            remoteStatus in setOf(AlertStatus.DETECTED, AlertStatus.ALERTING, AlertStatus.SNOOZED)
        ) {
            return Resolution.KEEP_LOCAL
        }
        if (remoteStatus == AlertStatus.ACKNOWLEDGED &&
            localStatus in setOf(AlertStatus.DETECTED, AlertStatus.ALERTING, AlertStatus.SNOOZED)
        ) {
            return Resolution.APPLY_REMOTE
        }

        // 4. SNOOZED <-> ALERTING (e.g., snooze expired -> ALERTING) is valid when remote is newer by revision/timestamp.
        return resolveEntity(
            localRevision = localRevision,
            localServerUpdatedAtMs = localServerUpdatedAtMs,
            localIsDeleted = localIsDeleted,
            remoteRevision = remoteRevision,
            remoteServerUpdatedAtMs = remoteServerUpdatedAtMs,
            remoteIsDeleted = false,
            hasPendingLocalWrite = hasPendingLocalWrite,
            pendingOperation = pendingOperation
        )
    }

    private fun isTerminal(status: AlertStatus): Boolean =
        status == AlertStatus.RESOLVED || status == AlertStatus.DISMISSED || status == AlertStatus.EXPIRED

    private fun terminalTieBreaker(status: AlertStatus): Int = when (status) {
        AlertStatus.RESOLVED -> 3
        AlertStatus.DISMISSED -> 2
        AlertStatus.EXPIRED -> 1
        else -> 0
    }
}
