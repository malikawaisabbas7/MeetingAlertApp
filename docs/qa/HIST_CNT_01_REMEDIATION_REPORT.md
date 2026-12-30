# Stage H — `HIST-CNT-01` Data Integrity Remediation Report

**Issue:** `HIST-CNT-01` (P2 — Session Mention Count Integrity)  
**Date:** 2026-12-23  
**Status:** **`CLOSED — VERIFIED PASS (67/67 Unit + 6/6 Real SQLite Instrumentation on TECNO LD7)`**  
**Schema Migration:** **None required** (Room remains at `version = 3`)  
**Production Touched:** **No** (`com.meetingalert.app` and production Firebase untouched)

---

## 1. Original Root Cause
1. **Simulator session reset:** `SimulatorScreen.kt:159` called `sessionRepository.saveSession(MeetingSession(sessionId = "sim_session_${user.userId}", ..., /* default mentionCount = 0 */))` on every simulator run, overwriting existing `mentionCount` back to `0` and clobbering `startedAtEpochMs`.
2. **Non-atomic read-modify-write:** `RepositoryImpls.kt:728` (`recordEvent()`) read `session` and wrote `session.copy(mentionCount = session.mentionCount + 1)` without a transaction or duplicate `eventId` guard. `updateEventStatus()` used a similar read-modify-write for `acknowledgedCount` and `resolvedCount`.
3. **Downstream impact:** `HistoryScreen.kt:395` displayed stale `mentionCount`, `HistoryFilter.UNRESOLVED` (`HistoryScreen.kt:157`) filtered on `mentionCount > resolvedCount`, and `Mappers.kt:331` / `FirestoreInboundSyncManager.kt:447` propagated counts to/from Firestore.

## 2. Remediation Implemented (Narrowly Scoped)
- **[Daos.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/main/java/com/meetingalert/app/data/local/dao/Daos.kt)**
  - `MeetingSessionDao.upsertPreservingCounts(entity)`: `@Transaction` that preserves `startedAtEpochMs`, `mentionCount`, `acknowledgedCount`, `resolvedCount`, `serverUpdatedAtEpochMs` and bumps `syncRevision` when updating an existing non-deleted session.
  - `MeetingSessionDao.recomputeCounts(sessionId, now)`: recomputes all three session counters directly from SQLite `COUNT(*)` over `mention_events WHERE sessionId = :sessionId AND isDeleted = 0`.
  - `MentionEventDao.insertIfAbsent(entity)` (`OnConflictStrategy.IGNORE`): atomic duplicate `eventId` guard returning `-1L` when already present.
  - `MentionEventDao.insertEventAndRecomputeSession(entity, now)` & `upsertEventAndRecomputeSession(entity, now)`: atomic `@Transaction` methods combining event write + exact SQLite `COUNT(*)` recomputation.
- **[RepositoryImpls.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/main/java/com/meetingalert/app/data/repository/RepositoryImpls.kt)**
  - Added JVM-safe `buildSessionPayload(entity)` including `"syncRevision"` alongside `mentionCount`, `acknowledgedCount`, and `resolvedCount`.
  - `MeetingSessionRepositoryImpl.saveSession()`: uses `upsertPreservingCounts()` and syncs the merged payload.
  - `MentionEventRepositoryImpl.recordEvent()`: uses `insertEventAndRecomputeSession()`; returns immediately without double-counting or enqueueing duplicate sync on duplicate `eventId`; enqueues updated `MEETING_SESSION` sync payload for non-`local_` users on real inserts.
  - `MentionEventRepositoryImpl.updateEventStatus()`: uses `upsertEventAndRecomputeSession()` and enqueues updated `MEETING_SESSION` sync payload.
- **[SimulatorScreen.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/main/java/com/meetingalert/app/presentation/simulator/SimulatorScreen.kt)**
  - Loads existing session via `sessionRepository.observeSession(sessionId).first()` and reuses it (updating only `profileId` / `profileName`) instead of constructing a fresh `mentionCount = 0` session.
- **Reconciliation semantics:** Because every new event insert and status update now recomputes `mentionCount`, `acknowledgedCount`, and `resolvedCount` directly from live non-deleted `mention_events`, drifted local Room counts self-heal automatically without deleting any events. Cloud records are not silently rewritten.

## 3. Regression Tests Added & Updated
- **[SessionCountIntegrityTest.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/test/java/com/meetingalert/app/data/repository/SessionCountIntegrityTest.kt)** (5 unit tests — **PASS**)
  - `saveSession preserves merged mentionCount and syncRevision in PendingSync payload`
  - `recordEvent inserts once and syncs updated session counts`
  - `duplicate recordEvent does not double-count or enqueue duplicate sync`
  - `failed recordEvent returns error and does not enqueue sync`
  - `buildSessionPayload serializes counts and syncRevision accurately`
- **[SessionCountIntegrityAndroidTest.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/androidTest/java/com/meetingalert/app/data/local/SessionCountIntegrityAndroidTest.kt)** (4 real SQLite Room tests — **PASS on `TECNO LD7`**)
  - `newAndReusedSessionPreserveCountsEventsAndStartTime`
  - `duplicateEventDoesNotDoubleCount`
  - `concurrentEventInsertsProduceExactCountAndMatchEvents` (10 parallel `Dispatchers.IO` coroutines against real Room SQLite)
  - `statusUpdatesAndFailedForeignKeyInsertMaintainExactCounts` (includes `mentionCount > resolvedCount` check and FK violation rollback)
- Updated test mocks in [OutboundSyncHardeningTest.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/test/java/com/meetingalert/app/data/sync/OutboundSyncHardeningTest.kt) and [ProfileEligibilityAndSyncTest.kt](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/app/src/test/java/com/meetingalert/app/data/repository/ProfileEligibilityAndSyncTest.kt).

## 4. Verification Results

| Check | Status | Evidence |
|---|---|---|
| `testStagingDebugUnitTest` | **PASS** | `12 suites, 67/67 passed, 0 failed, 0 skipped` |
| `lintStagingDebug` | **PASS** | `0 errors, 26 warnings` (no new warnings) |
| `assembleStagingDebug` | **PASS** | APK compiled cleanly |
| `compileStagingDebugAndroidTestKotlin` / `packageStagingDebugAndroidTest` | **PASS** | Test APK compiled cleanly |
| `connectedStagingDebugAndroidTest` / `am instrument -w` | **PASS** | `TECNO LD7` (`06128250C9000699`, Android 10 / API 29) — `DatabaseMigrationTest:..` (2/2) + `SessionCountIntegrityAndroidTest:....` (4/4) → **`OK (6 tests)` in `1.008s`** |
| `installStagingDebug` (`--no-streaming`) | **PASS** | Staging APK (`28,810,258 bytes`) & test APK (`1,271,736 bytes` → `Success`) installed; test package cleanly uninstalled (`Success`) |
| Production (`com.meetingalert.app` / `meetingalertapp`) | **UNTOUCHED** | Zero changes |

## 5. Closure
All required JVM unit tests (**67/67**), lint (**0 errors**), staging build, and real SQLite Room instrumentation tests (**6/6 on `TECNO LD7`**) passed. **`HIST-CNT-01` is now CLOSED.** Ready for Phase 6 planning *(note: Blaze-dependent cloud features remain `BLOCKED`, and `PROF-FAB-01` P4 remains open as minor polish)*.
