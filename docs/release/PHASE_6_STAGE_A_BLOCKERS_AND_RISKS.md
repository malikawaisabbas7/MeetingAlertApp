# Phase 6 — Stage A: Blockers, Risks & Open Issues (READ-ONLY)

**Date:** 2026-12-24  

---

## 1. Release Blockers (Must Resolve Before Play Store Publish)

| ID | Severity | Type | Description | Required Action |
|---|---|---|---|---|
| **REL-SIGN-01** | **P1 — Blocker** | Build Config | `app/build.gradle.kts` has no `signingConfigs` or release keystore wiring for `release` builds. | Add property/env-driven `signingConfig` (never commit keystore/passwords) and sign AAB/APK locally. |
| **REL-PROGUARD-01** | **P1 — Blocker (Risk)** | Build / Runtime | `app/proguard-rules.pro` is nearly empty while `isMinifyEnabled = true` and `isShrinkResources = true` on `release`. | Run `assembleProdRelease` / `bundleProdRelease`, add any required keep rules, and smoke-test release APK on device. |
| **BLAZE-01** | **P1 — External Blocker** | Backend / Cloud | Firebase staging/production remain on Spark plan; Cloud Functions (`onMentionEventCreated`, `onMentionEventUpdated`, `deleteUserAccountData`), Cloud Scheduler (`recoverPendingDeliveries`), live multi-device FCM (`FCM-01`), and live callable account deletion (`DEL-01`) cannot be deployed or verified live. | Upgrade Firebase to Blaze when billing issue is resolved, deploy to **staging first**, and verify end-to-end. |

## 2. Security & Quality Risks

| ID | Severity | Type | Description | Required Action |
|---|---|---|---|---|
| **SEC-BACKUP-01** | **P2 — Medium** | Privacy | `android:allowBackup="true"` in `AndroidManifest.xml:12` without exclusions can back up Room DB (`meeting_alert.db`) and DataStore. | Set `android:allowBackup="false"` or add `data_extraction_rules.xml` in Stage B. |
| **QA-AUTH-01** | **P2 — Coverage Gap** | QA | Fresh Phase 5/6 physical screenshots & walkthroughs pending for Onboarding, Sign In, Register, Forgot Password, Profile alias CRUD, and destructive Sign Out / Delete Account. | Execute safely in Phase 6.3 using a dedicated disposable staging test account. |
| **SEC-DL-01** | **P3 — Low** | Hardening | `MainActivity.kt:145-150` accepts `EXTRA_EVENT_ID` without length/charset validation. | Add defensive validation in Stage B. |
| **USB-ADB-01** | **P3 — Env Risk** | Tooling | `TECNO LD7` USB link intermittently drops during streamed installs (`--no-streaming` pushed cleanly in 1.9s). | Use rear USB port, new cable, or Wi-Fi ADB (`adb tcpip 5555`) for future test runs. |

## 3. Minor Open UI Polish (Non-Blocking)
- **`PROF-FAB-01` (P4 — Open):** `+` FAB slightly overlaps Delete icon on 2nd profile card in `MeetingProfilesScreen` before scrolling (`g_reg_profiles.png`). Fix with extra bottom padding on the `LazyColumn` in Stage B.
- **Stage E optional polish (deferred):** Long device-name wrapping in `SettingsScreen.kt`; default M3 vertical slider thumb in `NotificationSettingsScreen.kt`.

## 4. Recently Closed High-Value Fixes (Retained)
- **`HIST-CNT-01` (P2 — CLOSED):** Atomic SQLite `@Transaction` + `COUNT(*)` recomputation, `insertIfAbsent` dedupe, `upsertPreservingCounts`, `SimulatorScreen` session reuse fix — verified with `67/67` unit tests + `6/6` real SQLite Room tests on `TECNO LD7`.
- **`MPR-ACTIVE-01`, `MPR-SYNC-01`, `DASH-02`, `SET-02`, `NSET-01`, `UI-01`, `THEME-01`, `NAV-UX-01`, `UI-RAD-01`, `SIM-UI-01`:** All CLOSED.
