# Phase 6 — Stage B: Security & Release Configuration Decisions

**Date:** 2026-12-24  

## 1. Backup Policy Decision (`SEC-BACKUP-01`)
- **Local data audited:**
  - Room DB (`meeting_alert.db`): user profile (email, roll number, employee ID, aliases), meeting profiles, keywords, sessions, mention events (caption context), devices/FCM tokens, `pending_sync` queue.
  - DataStore (`user_preferences`): `onboarding_completed`, `theme_mode`, `last_sync_timestamp`, `dev_local_user_id`, `dev_local_email`.
  - SharedPreferences: Firebase Auth internal session storage.
- **Policy chosen:** **Exclude all local DB, DataStore, and SharedPreferences from both cloud backup and device-to-device transfer** (`android:allowBackup="false"`, `backup_rules.xml` for API 26–30, `data_extraction_rules.xml` for API 31+).
- **Rationale:** Cloud-authenticated users restore all data securely from Firestore after signing in; excluding local files prevents sensitive caption context, identifiers, cached FCM tokens, and local-dev sessions from transferring across devices via backup.
- **Usability trade-off:** Offline-only local-dev data is intentionally not migrated when switching phones.

## 2. Deep-Link Validation Decision (`SEC-DL-01`)
- **Actual ID contract verified:** Simulator uses `"sim_evt_${UUID.randomUUID()}"` (~44 chars); Firestore document IDs use `[A-Za-z0-9_-]`.
- **Rule implemented:** `DeepLinkValidator.sanitizeEventId()` accepts trimmed strings of length `1..128` matching `^[A-Za-z0-9_-]+$`; rejects null, blank, oversized, path-traversal, query, space, or SQL-injection strings silently (`null`) without crashing or querying Room/network.

## 3. Secure Release Signing Procedure (`REL-SIGN-01`)
**Never commit keystores or passwords.** To produce a signed release build later:
1. Generate a keystore **outside** the repository (e.g., via `keytool -genkey -v -keystore meeting-alert-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias meeting-alert`).
2. Back up the `.jks` file and passwords securely (password manager / encrypted vault).
3. Supply these environment variables (or equivalent Gradle properties in `~/.gradle/gradle.properties`, never in the repo):
   - `MEETING_ALERT_KEYSTORE_PATH`
   - `MEETING_ALERT_KEYSTORE_PASSWORD`
   - `MEETING_ALERT_KEY_ALIAS`
   - `MEETING_ALERT_KEY_PASSWORD`
4. Run `.\gradlew.bat bundleProdRelease` (or `assembleStagingRelease` for signed R8 smoke testing).

## 4. Open External Blocker (`BLAZE-01`)
Firebase staging/production remain on the **Spark** plan. Deployed Cloud Functions (`onMentionEventCreated`, `onMentionEventUpdated`, `deleteUserAccountData`), Cloud Scheduler recovery (`recoverPendingDeliveries`), live multi-device FCM (`FCM-01`), and live callable account deletion (`DEL-01`) remain **`OPEN / BLOCKED`**.
