# Regression Test Report — Phase 5 COMPLETE (Stage G)

> **Date:** 2026-12-23  
> **Recommendation:** **`READY WITH KNOWN ISSUES`**

| Suite | Environment | Result |
|---|---|---|
| Android Unit Tests (`testStagingDebugUnitTest`) | JVM (Stage H) | **PASS** — `12 suites, 67/67 passed` (0 fail, 0 err, 0 skip; includes 5 new `SessionCountIntegrityTest` tests) |
| Android Lint (`lintStagingDebug`) | Gradle CLI (Stage H) | **PASS** — `0 errors, 26 warnings` (all pre-existing; 0 new warnings) |
| Staging APK Build (`assembleStagingDebug`) | Gradle CLI (Stage H) | **PASS** (`com.meetingalert.app.staging`, `meetingalertapp-staging`, `USE_FIREBASE_EMULATOR=false`) |
| Production APK Build (`assembleProdDebug`) | Gradle CLI (Stage G) | **PASS** (`com.meetingalert.app`, `meetingalertapp`, emulator hard-locked `false`; **not installed/launched**) |
| Cloud Functions & Firestore Rules (`npm --prefix functions test`) | Local Emulators (Phase 4 baseline) | **PASS** — `14/14 passed` (unchanged) |
| Room SQLite Instrumentation (`am instrument -w`) | `TECNO LD7` (Stage H) | **PASS** — `DatabaseMigrationTest` (2/2) + `SessionCountIntegrityAndroidTest` (4/4) → **`OK (6 tests)` in `1.008s`** |
| Cold Launch & 5-Tab Walkthrough | `TECNO LD7` (Android 10, API 29) | **PASS** (`Status: ok`, `TotalTime: 4821ms`, PID `2447` alive; `g_reg_*.png`) |
| `NSET-01` Slider Persistence | `TECNO LD7` (Stage E) | **PASS** (`30s → 62s` persisted across reopen; `e_nset01_persisted.png`) |
| `SIM-UI-01` Simulator Pill Wrapping | `TECNO LD7` (Stage F) | **PASS** (`f_simulator_scenarios_fixed.png`, `f_simulator_bottom_fixed.png`) |
| Fresh Auth & Onboarding Screenshots | `TECNO LD7` | **NOT TESTED** (kept staging data intact; no sign-out or clear-data) |
| Sign Out / Delete Account Execution | `TECNO LD7` | **NOT TESTED** (destructive on live account) |
| **`HIST-CNT-01` Data Integrity** | Unit + Real SQLite (`TECNO LD7`) | **CLOSED (PASS)** — see [HIST_CNT_01_REMEDIATION_REPORT.md](file:///E:/ANDROID%20APPS%20by%20Awais%20Abbas/MeetingAlertApp%20Folder/MeetingAlertApp/docs/qa/HIST_CNT_01_REMEDIATION_REPORT.md) |
| Cloud / Blaze-Dependent Scenarios | Firebase Blaze | **BLOCKED** (Functions deploy, Scheduler recovery, live FCM, live callable delete) |
