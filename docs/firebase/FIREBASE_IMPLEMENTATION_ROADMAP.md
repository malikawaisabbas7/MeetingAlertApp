# Firebase Implementation Roadmap — Meeting Alert

> **Approach:** Incremental, verifiable stages. Keep the verified Android MVP working at every stage.

---

## Stage 1 — Architecture Audit & Blueprint *(Current Milestone — Complete)*
- Audit existing codebase, `google-services.json`, `firestore.rules`, Room DAOs, `SyncWorker`, `AuthRepositoryImpl`, and `MeetingAlertMessagingService`.
- Deliver the 8 Firebase design documents under `docs/firebase/`.
- **Gate:** User review & approval before modifying code.

## Stage 2 — Firebase Auth & Session Lifecycle Hardening
- Add `FirebaseModule` in `di/Modules.kt`.
- Introduce `SessionLifecycleCoordinator`:
  - Fetch & register FCM token on Firebase login/startup.
  - Clear device FCM token on sign-out before `auth.signOut()`.
  - Isolate local dev sessions (`isLocalDevSession`) from Firestore/SyncWorker.
- Add re-authentication handling (`FirebaseAuthRecentLoginRequiredException`) in `AuthRepositoryImpl.deleteAccount()` + UI prompt.
- **Verify:** Unit tests + sign-in/register/reset/sign-out on `TECNO_LD7`.

## Stage 3 — Room v2 Migration & Outbound Sync Completeness
- Add `DeviceEntity` + `updatedAtEpochMs` / sync metadata via `Migration(1, 2)` (with `schemas/2.json` exported).
- Fix missing `PendingSyncDao` enqueues in `MeetingProfileRepositoryImpl` (`duplicateProfile`, `setActiveProfile`, `setProfileEnabled`, `setKeywordEnabled`), `MeetingSessionRepositoryImpl`, `AlertSettingsRepositoryImpl`, and `DeviceRepositoryImpl.removeDevice`.
- Fix `SyncWorker` to **never** delete `PendingSyncEntity` on `MAX_RETRIES`, enforce `currentUser.uid == item.userId`, and coalesce duplicate pending entries.
- **Verify:** Room `MigrationTestHelper` + `SyncWorker` tests + existing 17 unit tests.

## Stage 4 — Inbound Firestore Sync & Conflict Resolution
- Implement `FirestoreInboundSyncManager` with snapshot listeners for `users/{uid}`, `meetingProfiles`, `keywords`, `devices`, `alertSettings/default`, `meetingSessions`, and `mentionEvents`.
- Implement LWW + monotonic `AlertStatus` conflict resolution + soft-delete tombstones (`isDeleted`).
- Wire `DeviceRepositoryImpl.observeDevices()` to Room-cached Firestore devices.
- **Verify:** Multi-device/Console Firestore edit → live Room UI update without outbound echo loop.

## Stage 5 — FCM Deep Linking, Cloud Functions & Hardened Rules
- Wire `EXTRA_EVENT_ID` deep-link handling in `MainActivity.kt`.
- Add `eventId` deduplication and parent `MeetingSession` guard in `MeetingAlertMessagingService.kt`.
- Initialize `functions/` TypeScript Cloud Functions (`onMentionEventCreated`, `onMentionEventUpdated`, `deleteUserAccountData`) and deploy.
- Deploy hardened `firestore.rules`.
- **Verify:** Firebase Emulator Rules tests + end-to-end FCM push & cross-device `STATUS_UPDATE` on `TECNO_LD7`.

## Stage 6 — Production Readiness & Final Verification
- Add Firebase Crashlytics + App Check (Play Integrity).
- Run full `testDebugUnitTest`, `connectedDebugAndroidTest` (Room + Compose), `lintDebug`, and `assembleRelease` verification.
- **Next Major Milestone After Stage 6:** Chrome Extension (Manifest V3) integration using the verified Firestore + `EVENT_CONTRACT.md` pipeline.

---

## Required Environment & Console Checklist
1. **Android (`app/google-services.json`):** Already present in `app/google-services.json` (verify SHA-1/SHA-256 fingerprints are registered in Firebase Console for `com.meetingalert.app` before enabling App Check / Release builds).
2. **Firebase Console:**
   - Enable **Email/Password** provider in Firebase Authentication.
   - Ensure **Cloud Firestore** database `(default)` is created and deploy updated `firestore.rules`.
   - Upgrade to **Blaze (pay-as-you-go)** plan when deploying **Cloud Functions v2** (required by Firebase for Cloud Functions / Cloud Build).
3. **Local Cloud Functions Tooling (Stage 5):** Node.js 20 LTS + `firebase-tools` CLI (`firebase login`, `firebase init functions`).
