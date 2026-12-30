# Two-Way Synchronization Engine Design — Meeting Alert

> **Goal:** Reliable, loop-free, offline-first synchronization between Room (`PendingSyncEntity`) and Cloud Firestore.

---

## 1. End-to-End Sync Architecture

```
LOCAL MUTATION (UI / Notification Action)
  │
  ├─► 1. Write to Room DAO (@Upsert) + enqueue PendingSyncEntity (atomic @Transaction)
  ├─► 2. Schedule SyncWorker (NetworkType.CONNECTED)
  │
  ▼
OUTBOUND: SyncWorker
  ├─► Guard: Firebase configured AND currentUser != null AND !isLocalDevSession
  ├─► Guard: item.userId == currentUser.uid (never push another user's rows)
  ├─► Batch/ordered upload to Firestore with updatedByDeviceId + serverUpdatedAt
  └─► On success: delete PendingSyncEntity; update lastSyncTimestamp
      On transient error: exponential backoff (Result.retry()), DO NOT drop data!

INBOUND: FirestoreInboundSyncManager (active while signed in to Firebase)
  ├─► Snapshot listeners on:
  │     users/{uid}, meetingProfiles, keywords (per profile or collectionGroup),
  │     alertSettings/default, devices, meetingSessions, mentionEvents
  ├─► Filter out local echoes (metadata.hasPendingWrites == true)
  ├─► Apply conflict resolution policy against local Room row
  └─► Upsert directly into Room DAOs WITHOUT enqueuing PendingSyncEntity (no loop!)
```

---

## 2. Fixing Existing Outbound Sync Gaps

During the audit, the following mutations were found to bypass `PendingSyncDao`:
1. `MeetingProfileRepositoryImpl.duplicateProfile()` — must enqueue `MEETING_PROFILE` + each copied `KEYWORD`.
2. `MeetingProfileRepositoryImpl.setActiveProfile()` — must enqueue affected `MEETING_PROFILE` records (previous active `isActive=false` + new active `isActive=true`).
3. `MeetingProfileRepositoryImpl.setProfileEnabled()` — must enqueue `MEETING_PROFILE`.
4. `MeetingProfileRepositoryImpl.setKeywordEnabled()` — must enqueue `KEYWORD`.
5. `MeetingSessionRepositoryImpl.saveSession()` — must enqueue `MEETING_SESSION`.
6. `AlertSettingsRepositoryImpl.saveSettings()` — must enqueue `ALERT_SETTINGS`.
7. `DeviceRepositoryImpl.removeDevice()` — must enqueue `DEVICE` `DELETE`.

### Outbox Coalescing & Retry Policy
- **Coalescing:** Before inserting a `PendingSyncEntity`, check if an unattempted/pending row for `(userId, entityType, entityId)` already exists; if so, replace its `payloadJson` and `operation` (unless `DELETE` supersedes `UPSERT`) so rapid edits don't flood Firestore.
- **No Silent Deletion on Max Retries:** Remove the current `if (item.retryCount >= MAX_RETRIES) pendingSyncDao.deleteById(item.syncId)` behavior! Instead:
  - For transient errors (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, offline): keep in `pending_sync` and return `Result.retry()` with WorkManager exponential backoff.
  - For permanent auth/permission errors (`UNAUTHENTICATED`): pause sync without deleting queued rows until user re-authenticates.
  - Only delete a `PendingSyncEntity` on confirmed Firestore write success or explicit account deletion/sign-out wipe.

---

## 3. Inbound Synchronization & Loop Prevention

1. **Dedicated `FirestoreInboundSyncManager` (`@Singleton`):**
   - Managed by `SessionLifecycleCoordinator`: starts on Firebase sign-in, detaches all `ListenerRegistration`s on sign-out or `onCleared`.
   - **Echo / Loop Prevention:**
     - Ignore snapshots where `snapshot.metadata.isFromCache` for overwrite decisions when newer local pending writes exist, and skip documents where `doc.metadata.hasPendingWrites` is true.
     - Inbound handler calls internal Room DAO `@Upsert` / `deleteById` methods **directly** (or via `applyRemote*` repository methods) that **never** write to `PendingSyncDao`.
   - **Foreign-Key Safety (`MentionEventEntity` → `MeetingSessionEntity`):**
     - Before upserting an inbound `MentionEventEntity`, check `sessionDao.getById(event.sessionId)`. If missing (e.g., race condition between `mentionEvents` and `meetingSessions` listeners), fetch `users/{uid}/meetingSessions/{sessionId}` from Firestore or insert a placeholder `MeetingSessionEntity` first so Room never throws `SQLiteConstraintException`.

---

## 4. Conflict Resolution Policy

| Scenario | Policy | Rationale |
|---|---|---|
| **Two devices edit same `UserProfile`, `MeetingProfile`, `Keyword`, or `AlertSettings`** | **Last-Write-Wins (LWW) by `updatedAtEpochMs`** (tie-broken by `serverUpdatedAt`). Pending local unsynced writes (`pending_sync` exists for `entityId`) are preserved locally until flushed, or compared against remote `updatedAtEpochMs`. | Simple, deterministic, avoids silent overwrite of newer edits. |
| **`MentionEvent.status` transitions** | **Monotonic Lifecycle Precedence + Timestamp:** `RESOLVED` / `DISMISSED` / `EXPIRED` > `ACKNOWLEDGED` > `SNOOZED` > `ALERTING` > `DETECTED`. A stale `ALERTING` snapshot must **never** revert an already `ACKNOWLEDGED` or `RESOLVED` alert! | Prevents zombie alarms after a user acknowledges/resolves an alert on another device. |
| **Offline modifications & extended offline reconnection** | Local mutations queue in `pending_sync` (persisted in SQLite). On reconnect, `SyncWorker` flushes outbound queue first, then inbound snapshot listeners reconcile latest server state. | Guarantees offline-created profiles/keywords/acknowledgements are never lost. |
| **Deleted records across devices** | Soft-delete tombstones (`isDeleted = true`, `deletedAtEpochMs`) propagate via Firestore snapshots so offline devices learn about deletions on reconnect and delete the local Room row. | Hard deletes in Firestore would leave stale rows on offline devices if missed. |
| **Duplicate events (FCM + Firestore + Simulator)** | `MentionEventEntity` uses deterministic `eventId` as `@PrimaryKey` with `@Upsert`. Inbound sync checks if `eventId` already exists before incrementing `MeetingSession.mentionCount` or firing notifications. | Prevents duplicate notifications and inflated session counters. |
| **Failed uploads / downloads** | Outbound stays in `pending_sync` with backoff; inbound uses Firestore's built-in offline cache + reconnect listener resume. | Resilient to flaky mobile networks. |
