# Phase 6 — Stage C: Backup Policy Verification Report

**Date:** 2026-12-24  
**Issue:** `SEC-BACKUP-01`

## 1. Merged Manifest & XML Resource Verification

| Check | Status | Evidence |
|---|---|---|
| `android:allowBackup="false"` in merged `stagingDebug` manifest | **PASS** | Verified in `app/build/intermediates/merged_manifests/stagingDebug/processStagingDebugManifest/AndroidManifest.xml` |
| `android:dataExtractionRules="@xml/data_extraction_rules"` wired | **PASS** | Verified in merged `stagingDebug` manifest (API 31+ `<cloud-backup>` & `<device-transfer>` exclude `database`, `sharedpref`, `file/datastore`) |
| `android:fullBackupContent="@xml/backup_rules"` wired | **PASS** | Verified in `AndroidManifest.xml` & `res/xml/backup_rules.xml` (API 26–30 excludes `database`, `sharedpref`, `file/datastore`) |
| OS-level `dumpsys package` `ALLOW_BACKUP` check on `TECNO LD7` | **PASS** | `flags=[ DEBUGGABLE HAS_CODE ALLOW_CLEAR_USER_DATA ]` — `ALLOW_BACKUP` is **absent** (disabled by Android 10 PackageManager) |
| Live device-reset / restore / transfer test | **NOT TESTED** | Intentionally not performed (destructive device operation) |

## 2. Bonus Play Store Data-Safety Observation (from Merged Manifest)
- Transitive Firebase Analytics merges `com.google.android.gms.permission.AD_ID`, `ACCESS_ADSERVICES_ATTRIBUTION`, and `ACCESS_ADSERVICES_AD_ID` into the final manifest.
- Flagged for **Phase 6 Stage D (Play Store Data Safety declaration review)** so the declaration accurately reflects SDK-added permissions (or disables Analytics ad-ID collection if undesired).
