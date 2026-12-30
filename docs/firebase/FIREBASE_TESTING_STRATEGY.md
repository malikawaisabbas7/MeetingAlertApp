# Firebase & Sync Testing Strategy — Meeting Alert

> **Baseline:** Preserve all 17 existing JVM unit tests (`app/src/test/...`) and expand coverage across Room, WorkManager, Sync, FCM, Cloud Functions, and Security Rules.

---

## 1. Test Pyramid & Scope

| Layer | Framework / Tooling | What to Verify |
|---|---|---|
| **Domain & Mapper Unit Tests (JVM)** | JUnit 4, Coroutines Test, MockK, Turbine | Conflict resolution (LWW + monotonic `AlertStatus` precedence), `PendingSync` coalescing, `MentionEvent` / `Keyword` / `MeetingSession` Firestore mappers, `AuthViewModel` error states. |
| **Room Database & Migration Tests (`androidTest`)** | `room-testing`, `MigrationTestHelper`, AndroidJUnit4 | `@Upsert` parent-child preservation (`MeetingProfile` → `Keyword`, `MeetingSession` → `MentionEvent`), `Migration(1, 2)` schema verification, `PendingSyncDao` ordering & retry counts. |
| **SyncWorker & DataRetentionWorker Tests (`androidTest` / Robolectric)** | `androidx.work:work-testing` (`TestListenableWorkerBuilder`) | Offline retry without data loss, `isLocalDevSession` skip guard, `userId` mismatch guard, successful flush updating `lastSyncTimestamp`. |
| **FCM & Notification Lifecycle Tests** | MockK + Unit/Instrumentation | `MENTION_ALERT` deduplication (existing `eventId` does not double-increment `mentionCount`), `STATUS_UPDATE` cancels `AlertRepetitionScheduler` + notification, missing `MeetingSession` handled safely before insert. |
| **Compose UI Tests (`androidTest`)** | `compose-ui-test-junit4` | Auth login/register/reset/error states, Connected Devices list, Account Deletion re-auth prompt, Sync status indicator on Dashboard. |
| **Firestore Security Rules Tests** | Firebase Emulator Suite (`@firebase/rules-unit-testing`) | Unauthenticated denied, cross-user read/write denied, `deliveries` client write denied, invalid `confidenceScore` (`-1`, `101`) denied, owner CRUD allowed. |
| **Cloud Functions Tests** | Firebase Emulator + `firebase-functions-test` / Jest | `onMentionEventCreated` sends data-only FCM to Android devices and prunes invalid tokens; `onMentionEventUpdated` sends `STATUS_UPDATE` on `ACKNOWLEDGED`/`RESOLVED`; `deleteUserAccountData` recursively deletes `users/{uid}`. |
| **Physical Device E2E (2-Device / Emulator + Device)** | `TECNO_LD7` + Firebase Console / Emulator | Offline profile edit → reconnect sync; simulated remote `mentionEvents` doc creation → Cloud Function → FCM wake-up on `TECNO_LD7` → Acknowledge on device → Firestore status update. |
