# Stage 6 Production Readiness — Meeting Alert

> **Status:** Staging/Emulator-verified architecture. Production deployment requires explicit authorization and Blaze plan activation.

## 1. Architecture Summary
- **Android Client:** Kotlin, Jetpack Compose, Material 3, MVVM + Clean Architecture, Hilt, Room v3 (`MIGRATION_1_2`, `MIGRATION_2_3`), WorkManager (`SyncWorker`, `DataRetentionWorker`), DataStore.
- **Firebase Cloud Backend:** Firebase Auth, Cloud Firestore (`firestore.rules`), Cloud Functions v2 (`onMentionEventCreated`, `onMentionEventUpdated`, `deleteUserAccountData`), FCM data-only push.
- **Account Isolation:** `SessionLifecycleCoordinator` + `FirestoreInboundSyncManager` + UID-scoped `SyncWorker` + `isLocalDevSession` isolation.

## 2. Operational & Cost Controls
- Outbound `PendingSyncDao.enqueueCoalesced` prevents write amplification on rapid edits.
- `DataRetentionWorker` prunes expired local events/sessions and 30-day-old soft-delete tombstones.
- `SyncWorker` classifies transient, auth, permission, and malformed-payload errors (`QUARANTINED`) without silent data loss.
- **Future Scheduled Maintenance:** A scheduled Cloud Function (`onSchedule`) can purge cloud tombstones and `deliveries` subcollections older than 30 days once deployed to production.

