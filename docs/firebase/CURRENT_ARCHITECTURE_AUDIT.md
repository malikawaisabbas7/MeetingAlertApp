# Current Architecture Audit — Meeting Alert Android MVP

> **Audit Scope:** Read-only inspection of the verified Android MVP baseline prior to Firebase Integration Phase 2+.  
> **Baseline Status:** 17 unit tests passing, `lintDebug` 0 errors, `assembleDebug` passing, physical-device regression checks verified on `TECNO_LD7`.

---

## 1. Executive Summary

Meeting Alert already has a clean **MVVM + Clean Architecture** separation (`presentation → domain ← data`), an offline-first **Room** database (`MeetingAlertDatabase` v1) with `@Upsert` parent-child preservation, **DataStore** preferences, **WorkManager** background workers (`SyncWorker`, `DataRetentionWorker`), and **Hilt** dependency injection.

However, **Firebase integration is currently partial (outbound-only scaffolding)**:
- Firebase SDKs (`auth`, `firestore`, `messaging`, `analytics`) and `app/google-services.json` are present.
- `FirebaseAuth` email sign-in/register/reset/delete is wired, with a `signInLocalDev` fallback.
- Outbound sync (`PendingSyncEntity` → `SyncWorker` → `FirestoreSyncRemoteDataSource`) exists for *some* mutations, but has critical gaps (silent data drop after 5 retries, no auth-state guard, missing enqueue calls on several repository methods).
- **Inbound Firestore synchronization** (`addSnapshotListener`) does **not** exist yet.
- **FCM token registration on login**, **notification deep-linking in `MainActivity`**, **Cloud Functions**, and **full cloud account deletion** are not yet implemented.

---

## 2. Layer-by-Layer Audit (Existing vs. Missing)

| Component | File(s) | Existing Implementation | Gaps / Risks Identified |
|---|---|---|---|
| **Build & Firebase Config** | `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/google-services.json` | Firebase BoM `35.3.0` (`auth`, `firestore`, `messaging`, `analytics`), `google-services` `4.4.4`, `google-services.json` present. | `firebase-crashlytics` and `firebase-appcheck` not configured; no `functions/` backend workspace in repo. |
| **DI Modules** | `di/Modules.kt` | `AppModule`, `DatabaseModule` (7 Room DAOs), `RepositoryModule` (8 `@Binds` bindings). | No `FirebaseModule` providing `FirebaseAuth`, `FirebaseFirestore`, `FirebaseMessaging` cleanly; `FirebaseAvailability` uses `getInstance()` directly. |
| **Room Entities & DAOs** | `data/local/entity/Entities.kt`, `data/local/dao/Daos.kt`, `MeetingAlertDatabase.kt` | 7 entities (`UserProfileEntity`, `MeetingProfileEntity`, `KeywordEntity`, `MeetingSessionEntity`, `MentionEventEntity`, `AlertSettingsEntity`, `PendingSyncEntity`). Uses `@Upsert` to prevent `ForeignKey.CASCADE` deletion. | `MentionEventEntity` has a strict `ForeignKey` on `MeetingSessionEntity(sessionId)` — an FCM or inbound event arriving before its `MeetingSessionEntity` will throw `SQLiteConstraintException`. No sync metadata columns (`syncStatus`, `serverUpdatedAt`, `deletedAt`, `updatedByDeviceId`). |
| **DataStore** | `data/local/datastore/UserPreferencesDataStore.kt` | Stores `theme_mode`, `onboarding_completed`, `monitoring_status`, `dev_local_user_id`, `dev_local_email`, `last_sync_timestamp`. | `last_sync_timestamp` is written by `SyncWorker` but not exposed in `PreferencesRepository` or Dashboard/Settings UI. |
| **Auth Repository & UI** | `AuthRepositoryImpl`, `AuthViewModel`, `AuthScreen` | Firebase email sign-in, register, password reset, `AuthStateListener` `Flow`, sign-out, local dev mode, `deleteAccount()`. | `signIn`/`register` do not hydrate Room from Firestore or register the FCM token. `signOut()` does not remove the device FCM token or stop listeners. `deleteAccount()` does not delete Firestore subcollections, does not handle `FirebaseAuthRecentLoginRequiredException`, and only clears `user_profiles` in Room. |
| **User Profile Repo** | `UserProfileRepositoryImpl` | `saveUserProfile` upserts Room, enqueues `USER_PROFILE` to `pending_sync`, schedules `SyncWorker`. | `deleteUserProfile` does not enqueue a cloud delete. No inbound Firestore listener. |
| **Meeting Profile & Keyword Repo** | `MeetingProfileRepositoryImpl` | `saveProfile`, `deleteProfile`, `saveKeyword`, `deleteKeyword` enqueue `PendingSyncEntity` and schedule `SyncWorker`. | `duplicateProfile()`, `setActiveProfile()`, `setProfileEnabled()`, and `setKeywordEnabled()` mutate Room **without** enqueuing `PendingSyncEntity`. No inbound Firestore listener. |
| **Meeting Session Repo** | `MeetingSessionRepositoryImpl` | `observeSessions`, `observeSession`, `saveSession`, `deleteExpiredSessions`. | `saveSession()` does **not** enqueue `MEETING_SESSION` to `PendingSyncEntity` or trigger `SyncWorker`. |
| **Mention Event Repo** | `MentionEventRepositoryImpl` | `recordEvent` and `updateEventStatus` upsert Room, update `MeetingSessionEntity` counters, enqueue `MENTION_EVENT`, and trigger `SyncWorker`. | `incrementRepetitionCount` is local-only (acceptable, should remain local). `recordEvent` unconditionally increments `session.mentionCount` — if called for an already-existing event (e.g., FCM + Firestore replay), it would double-count. |
| **Alert Settings Repo** | `AlertSettingsRepositoryImpl` | `observeSettings`, `getSettings`, `saveSettings` in Room. | `saveSettings()` does **not** enqueue `ALERT_SETTINGS` to `PendingSyncEntity`, even though `FirestoreSyncRemoteDataSource` already has an `"ALERT_SETTINGS"` branch. |
| **Device Repo** | `DeviceRepositoryImpl` | `registerCurrentDevice()` enqueues `"DEVICE"` to `PendingSyncEntity`. | `observeDevices()` returns a hardcoded single-item `flowOf(currentDevice)` instead of Room/Firestore devices. `removeDevice()` is a no-op stub. |
| **Outbound Sync** | `SyncWorker.kt`, `FirestoreSyncRemoteDataSource.kt` | WorkManager `OneTimeWorkRequest` with `NetworkType.CONNECTED`. Pushes `pending_sync` rows via `SetOptions.merge()` or `delete()`. | **Critical:** After `MAX_RETRIES = 5`, `SyncWorker` deletes the `PendingSyncEntity` (data loss). Does not verify `FirebaseAuth.currentUser?.uid == item.userId` before pushing, causing `PERMISSION_DENIED` retries in local-dev/signed-out states. |
| **Inbound Sync** | *(None)* | Not implemented. | No Firestore `addSnapshotListener` orchestration, no loop-prevention flag, no conflict resolution. |
| **FCM & Notifications** | `MeetingAlertMessagingService.kt`, `AlertNotificationManager.kt`, `AlertRepetitionScheduler.kt`, `NotificationActionReceiver.kt` | `onNewToken` registers token if user is logged in. `onMessageReceived` handles `STATUS_UPDATE` and new mention events, shows notification, schedules repetitions. | No initial `FirebaseMessaging.getInstance().token` fetch on login/startup. `MainActivity` ignores `EXTRA_EVENT_ID` deep-link extra. No event deduplication or parent `MeetingSession` pre-creation before `recordEvent()`. |
| **Data Retention** | `DataRetentionWorker.kt` | Periodic (1 day, battery-not-low) worker deleting expired `MentionEvent` and `MeetingSession` rows locally. | Only cleans Room; does not coordinate with Firestore TTL/retention or avoid re-downloading already-expired cloud docs. |
| **Firestore Rules** | `firestore.rules` | Owner-only `isOwner(userId)` rules for `users/{userId}` and subcollections; `confidenceScore` 0..100 check on `mentionEvents` create. | Missing immutability checks on `userId`/`createdAt`, missing Cloud-Function-only restriction on `deliveries`, missing schema/type validation. |
| **Tests** | `app/src/test/...` (4 test files, 17 unit tests) | Unit tests for `CaptionDetectionEngine`, `AlertLifecycle`, `UseCaseAndMapper`, and `ViewModelRegression`. | No `androidTest` Room/Compose instrumentation tests, no `SyncWorker` tests, no Firestore/Rules emulator tests. |

---

## 3. Architectural Strengths to Preserve

1. **Domain Isolation:** `domain/` has zero Android UI or Firebase dependencies; repository interfaces are clean and reusable.
2. **Offline-First Room Source of Truth for UI:** All screens observe Room `Flow`s (`observeProfiles`, `observeEvents`, etc.), ensuring instant UI responsiveness offline.
3. **`@Upsert` Cascade Fix:** Preserving `@Upsert` on parent DAOs (`MeetingProfileDao`, `MeetingSessionDao`) prevents `ForeignKey.CASCADE` data loss.
4. **Shared `EVENT_CONTRACT.md` Alignment:** `MentionEvent.toFirestoreMap()` and `schemaVersion = 1` already align with the future Chrome Extension contract.
