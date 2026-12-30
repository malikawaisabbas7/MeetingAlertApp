# Phase 6 — Stage A: Test Coverage Matrix (READ-ONLY)

**Date:** 2026-12-24  

| Area / Flow | Automated Unit | Real SQLite `androidTest` | Physical Device (`TECNO LD7`) | Live Cloud / Blaze | Overall Status |
|---|---|---|---|---|---|
| **Build & Environment Isolation** (`prod` vs `staging`) | **PASS** (`FirebaseEmulatorConfigTest`) | N/A | **PASS** (staging only; prod not installed) | N/A | **PASS** |
| **Android Lint** | **PASS** (`0 errors, 26 pre-existing warnings`) | N/A | N/A | N/A | **PASS** |
| **Room Migrations (`v1→v2→v3`) & FKs** | N/A | **PASS** (`DatabaseMigrationTest` 2/2) | **PASS** | N/A | **PASS** |
| **Session Counts & Concurrency (`HIST-CNT-01`)** | **PASS** (`SessionCountIntegrityTest` 5/5) | **PASS** (`SessionCountIntegrityAndroidTest` 4/4) | **PASS** (`OK (6 tests)` in `1.008s`) | **BLOCKED** (live cross-device sync) | **PASS (Local)** |
| **Detection Engine & Matching** | **PASS** (`DetectionEngineTest`) | N/A | **PASS** (Phase 4) | N/A | **PASS** |
| **Alert Lifecycle** (`Ack`/`Snooze`/`Resolve`/`Dismiss`) | **PASS** (`AlertLifecycleTest`) | N/A | **PASS** (Phase 4; D3 non-terminal not re-run in Stage G) | **BLOCKED** (live FCM push) | **PASS (Local)** |
| **Meeting Profiles & Clear Active** | **PASS** (`ProfileEligibilityAndSyncTest` 6/6) | N/A | **PASS** (Stage D1) | **NOT TESTED** | **PASS (Local)** |
| **Keyword Management & Duplicate Validation** | **PASS** (`ViewModelRegressionTest`) | N/A | **PASS** (Stage D2) | **NOT TESTED** | **PASS (Local)** |
| **Dashboard & Theme (`Obsidian & Luminous Iris`)** | **PASS** | N/A | **PASS** (Stage B/C/G) | N/A | **PASS** |
| **Settings & `SET-02` Connected Devices** | **PASS** | N/A | **PASS** (Stage E/G) | **NOT TESTED** | **PASS** |
| **Notification Settings & `NSET-01` Sliders** | N/A | N/A | **PASS** (`30s → 62s` persisted, Stage E) | N/A | **PASS** |
| **Event Simulator & `SIM-UI-01`** | **PASS** (`ProfileEligibilityAndSyncTest`) | N/A | **PASS** (`f_simulator_scenarios_fixed.png`) | N/A | **PASS** |
| **Onboarding** | N/A | N/A | **NOT TESTED** (Phase 5/6 fresh screenshots) | N/A | **NOT TESTED** |
| **Auth (`SignIn`, `Register`, `ForgotPassword`)** | **PASS** (`AuthViewModelTest`, `SessionLifecycleAndAuthTest`) | N/A | **NOT TESTED** (Phase 5/6 fresh screenshots) | **NOT TESTED** (live reset) | **PARTIAL** |
| **User Profile Validation & Alias CRUD** | **PASS** (`ViewModelRegressionTest`) | N/A | **NOT TESTED** (visual only in Stage E) | **NOT TESTED** | **PARTIAL** |
| **Sign Out / Account Deletion (`DEL-01`)** | **PASS** (`AccountDeletionIntegrationTest`) | N/A | **NOT TESTED** (destructive on live account) | **BLOCKED** (callable fn) | **BLOCKED / NOT TESTED** |
| **Cloud Functions & Firestore Rules** | N/A | N/A | N/A | **PASS (Emulator 14/14)** / **BLOCKED (Live)** | **BLOCKED (Live)** |
| **Release Build (`assembleProdRelease` / R8)** | N/A | N/A | **NOT TESTED** | N/A | **NOT TESTED** |
