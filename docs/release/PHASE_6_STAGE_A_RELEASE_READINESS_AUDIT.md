# Phase 6 — Stage A: Android Release Readiness Audit (READ-ONLY)

**Date:** 2026-12-24  
**Scope:** Full read-only audit of release configuration, architecture, reliability, product flows, and automated checks.  
**Production Release Decision:** **`NO-GO`** *(for immediate Play Store / production publish — concrete release-engineering and Blaze-cloud gates remain open; see Section 6 & Blockers report).*

---

## 1. Build & Release Configuration Audit

| Item | Current Value / Config | Status | Notes |
|---|---|---|---|
| `namespace` / base `applicationId` | `com.meetingalert.app` | **PASS** | `prod`: `com.meetingalert.app`; `staging`: `com.meetingalert.app.staging` |
| Firebase project mapping | `prod` → `meetingalertapp`; `staging` → `meetingalertapp-staging` | **PASS** | Separate `src/prod/google-services.json` and `src/staging/google-services.json` |
| Emulator isolation | `prod`: `USE_FIREBASE_EMULATOR=false`, `FIREBASE_EMULATOR_HOST=""` | **PASS** | Hard-locked in `app/build.gradle.kts:34-38` |
| SDK levels | `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36` | **PASS** | Note: lint `OldTargetApi` flags newer SDK availability; no forced upgrade required yet |
| Versioning | `versionCode = 1`, `versionName = "1.0.0"` | **PASS** | Baseline v1.0.0; bump `versionCode` before each Play Store upload |
| Java / Kotlin toolchain | Java 17, AGP `9.4.1`, Kotlin `2.4.21`, KSP `2.3.16` | **PASS** | Consistent across `libs.versions.toml` and `build.gradle.kts` |
| Release `isMinifyEnabled` / `isShrinkResources` | Both `true` | **PASS (Risk)** | Configured, but **no `assembleProdRelease` has been run yet** |
| **Release Signing (`signingConfigs`)** | **Missing** | **FAIL (Blocker)** | `REL-SIGN-01`: `app/build.gradle.kts` defines no release keystore/signingConfig |
| **ProGuard / R8 Rules (`proguard-rules.pro`)** | Minimal (only `@Keep <methods>`) | **FAIL (Risk)** | `REL-PROGUARD-01`: Risk of stripping reflection/serialization classes under R8 until `assembleProdRelease` + smoke test pass |
| Debug-only routes & flags | `NavRoute.Simulator`, `LocalDevModeCard`, emulator banner gated by `BuildConfig.DEBUG` | **PASS** | Verified in `MainActivity.kt:378`, `DashboardScreen.kt:281`, `AuthScreen.kt:152,348`, `AuthViewModel.kt:272`, `RepositoryImpls.kt:228` |
| Network Security Config | No `res/xml/network_security_config.xml` | **PASS** | Android 9+ blocks cleartext by default; only `http://` string in `app/src/main` is debug+emulator-only hint (`AuthScreen.kt:350`) |

---

## 2. Reliability & Data-Integrity Audit

| Area | Status | Evidence |
|---|---|---|
| Room Schema & Migrations (`v1 → v2 → v3`) | **PASS** | `MeetingAlertDatabase.kt` (`exportSchema = true`); `DatabaseMigrationTest` 2/2 passed on `TECNO LD7` |
| Atomic Session Counts & Duplicate Prevention (`HIST-CNT-01`) | **PASS** | Fixed in Stage H (`Daos.kt`, `RepositoryImpls.kt`, `SimulatorScreen.kt`); **4/4** real SQLite tests (`SessionCountIntegrityAndroidTest`) + **5/5** unit tests passed |
| `PendingSync` Retry & Quarantine | **PASS** | Coalesced enqueue, error classification (transient vs auth/permission/malformed), no silent deletion after 5 retries (`OutboundSyncHardeningTest` passed) |
| Offline-first Operation | **PASS** | Room is local source of truth; `local_` dev accounts never enqueue cloud sync |
| WorkManager & Notifications | **PASS (Local)** | `FLAG_IMMUTABLE` on all `PendingIntent`s; `NotificationSettings` slider persistence verified (`NSET-01` `30s → 62s` on `TECNO LD7`) |
| Process Death Recovery (`ensureUserProfileExists`) | **PASS (Unit)** | Covered in `SessionLifecycleAndAuthTest`; live process-kill smoke test queued for Phase 6.3 |

---

## 3. Product Flow Audit Summary
- **Implemented & Visually Verified (Obsidian & Luminous Iris):** Dashboard, Meeting Profiles (+ non-destructive `Clear Active`), Keywords, Alert Center, Meeting History, Session Detail, Settings (+ `SET-02`), Notification Settings (+ `NSET-01`), User Profile, Event Simulator (+ `SIM-UI-01`).
- **Implemented, Fresh Visual/Interactive QA Pending (Non-Destructive Policy):** Onboarding, Sign In, Register, Forgot Password, User Profile alias CRUD round-trip, destructive Sign Out & Delete Account execution.
- **Minor Open UI Polish:** `PROF-FAB-01` (P4) — `+` FAB slightly overlaps Delete icon on 2nd profile card before scrolling (`g_reg_profiles.png`).

---

## 4. Automated Verification Evidence (Executed in Stage A)
- `testStagingDebugUnitTest`: **PASS** (`12 suites, 67/67 passed, 0 failed, 0 skipped`, UP-TO-DATE)
- `lintStagingDebug`: **PASS** (`0 errors, 26 warnings`, all pre-existing)
- `assembleStagingDebug`: **PASS** (UP-TO-DATE)
- `assembleProdDebug`: **PASS** (compiled cleanly with Stage H `HIST-CNT-01` fix; **NOT installed or launched**)
- `am instrument -w` (Stage H baseline on `TECNO LD7`): **PASS** (`OK (6 tests)` in `1.008s`)
- Cloud Functions & Firestore Rules Emulator (Phase 4 baseline): **PASS** (`14/14 passed`)

---

## 5. Recommended Phase 6 Implementation Stages
1. **Stage B — Release Hardening (Small Safe Fixes):**
   - Set `android:allowBackup="false"` (or add `data_extraction_rules.xml` excluding `meeting_alert.db` and DataStore) (`SEC-BACKUP-01`).
   - Add deep-link `EXTRA_EVENT_ID` sanity validation in `MainActivity.kt` (`SEC-DL-01`).
   - Review/add minimal necessary R8 keep rules and fix `PROF-FAB-01` bottom list padding (`MeetingProfilesScreen.kt`).
   - Add env/property-driven release `signingConfigs` template (never commit secrets or passwords).
2. **Stage C — Release Build Verification:**
   - Run `assembleProdRelease` (and `bundleProdRelease` once signing keystore is provided externally) and inspect R8 mapping/shrinker output.
3. **Stage D — Final Staging Physical-Device Regression:**
   - Fresh install, Onboarding, Auth (Sign In / Register / Forgot Password), Profile alias CRUD, Alert actions, Offline sync, and Account lifecycle on `TECNO LD7` (separate test account if testing deletion).
4. **Stage E — Blaze Staging Cloud Verification & Release Gate:**
   - Only after Firebase Blaze is enabled: deploy Cloud Functions + Rules to **staging**, verify `FCM-01`, `recoverPendingDeliveries`, and `DEL-01`, then revisit `GO / NO-GO`.

---

## 6. Explicit Release Decision
**`NO-GO` for production release right now.** Core Android engineering quality is high (`67/67` unit + `6/6` real SQLite + `0` lint errors), **but** missing release signing (`REL-SIGN-01`), unverified R8 release build (`REL-PROGUARD-01`), `allowBackup="true"` (`SEC-BACKUP-01`), Blaze-blocked cloud features, and remaining physical-device QA flows prevent a defensible Play Store release today.
