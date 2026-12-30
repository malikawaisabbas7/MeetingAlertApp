# Phase 6 — Stage A: Security & Privacy Audit (READ-ONLY)

**Date:** 2026-12-24  
**Scope:** Android manifest, permissions, exported components, deep links, logs, backup rules, Firestore security rules, auth/session lifecycle, and secret hygiene. *(No secret values printed.)*

---

## 1. Findings Matrix

| ID | Severity | Area | Finding | Status / Remediation |
|---|---|---|---|---|
| **SEC-BACKUP-01** | **P2 (Medium)** | Privacy / Data at Rest | `AndroidManifest.xml:12` sets `android:allowBackup="true"` with no `fullBackupContent` / `dataExtractionRules` exclusions. Local Room DB (`meeting_alert.db` containing caption context, emails, roll numbers, employee IDs) and DataStore preferences could be backed up to Google Drive / device transfer. | **OPEN** — Set `android:allowBackup="false"` or add explicit exclusion rules in Stage B. |
| **SEC-DL-01** | **P3 (Low)** | Deep-Link Hardening | `MainActivity.kt:145-150` reads `EXTRA_EVENT_ID` from exported launcher `Intent` without length/charset validation. Note: `AlertsScreen` queries only the authenticated user's Room rows, so cross-account leakage is blocked. | **OPEN** — Validate non-blank, max length (e.g., `<= 128`), and safe charset (`[A-Za-z0-9_-]`) in Stage B. |
| **SEC-RULES-01** | Info | Firestore Rules | Rules enforce `isOwner(userId)` (`request.auth.uid == userId`), `ownerUnchanged(userId)`, `confidenceScore in 0..100`, valid status enum, `users/{uid}` client delete forbidden (`false`), and `deliveries` client write forbidden (`false`). | **PASS** (14/14 emulator tests in Phase 4 baseline) |
| **SEC-COMP-01** | Info | Exported Components | Only `MainActivity` is `exported="true"` (`MAIN`/`LAUNCHER`). `NotificationActionReceiver`, `MeetingAlertMessagingService`, and `InitializationProvider` are `exported="false"`. | **PASS** |
| **SEC-PI-01** | Info | PendingIntents | Both `AlertNotificationManager.kt:92,167` intents use `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE` (Android 12+ compliant). | **PASS** |
| **SEC-PERM-01** | Info | Permissions | Only `INTERNET`, `POST_NOTIFICATIONS`, `VIBRATE`, `WAKE_LOCK`. **No** microphone, contacts, call logs, storage, or location permissions requested. | **PASS** |
| **SEC-LOG-01** | Info | Logging Hygiene | Only 7 `Log.w` calls in `FirestoreInboundSyncManager.kt` (error codes / schema versions only). **Zero** PII, emails, tokens, or caption context logged. | **PASS** |
| **SEC-HTTP-01** | Info | Cleartext Traffic | Only `http://` string in `app/src/main` is debug+emulator-only UI hint (`AuthScreen.kt:350`). Android 9+ blocks cleartext by default. | **PASS** |
| **SEC-DBG-01** | Info | Debug Isolation | `NavRoute.Simulator`, `LocalDevModeCard`, and emulator banner all strictly guarded by `BuildConfig.DEBUG`. `prod` hard-locked off Firebase Emulators. | **PASS** |
| **SEC-DEL-01** | Info (Blaze-Blocked) | Account Deletion | Client cannot directly delete `/users/{uid}` in Firestore (`allow delete: if false`); relies on authenticated callable Cloud Function `deleteUserAccountData` with recent-login re-auth. | **BLOCKED** (Spark plan — live deletion unverified) |
| **SEC-KEY-01** | Info | Secret Hygiene | No signing passwords, private keys, or `.env` secrets found in audited source/Gradle files. `google-services.json` files are flavor-isolated (`src/prod`, `src/staging`). | **PASS** *(confirm `.gitignore` before publishing repo)* |

---

## 2. Privacy Summary
- No microphone recording or hidden caption scraping on Android.
- `retainCaptionContext` setting honored when creating simulated/local mention events.
- `local_` dev accounts never write to Firestore or enqueue `PendingSyncEntity`.
- Account-scoped Room queries & UID validation prevent cross-account data leaks on sign-out/switch.
