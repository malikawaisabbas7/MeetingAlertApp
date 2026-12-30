# Implementation Roadmap — Meeting Alert

## Milestone 1: Documentation & Project Foundation
- Complete `docs/` specifications.
- Set up Gradle Kotlin DSL, Version Catalog (`libs.versions.toml`), Hilt, Compose Material 3 Design System, Navigation, Room database, DataStore, and Domain layer.
- Validate compilation and domain/DB unit tests.

## Milestone 2: Onboarding, Auth & User Profile
- Onboarding flow (6 steps, honest extension disclosure, notification permission rationale).
- Firebase Auth repository + dev-only local fallback when `google-services.json` is absent.
- User Profile screen (full name, preferred name, aliases, roll number, employee ID).

## Milestone 3: Meeting Profiles & Keyword Management
- Meeting Profiles CRUD, Duplicate, Activate/Deactivate.
- Keyword Management per profile (category, matching mode, priority, enabled toggle).
- Rule-based detection engine unit tests.

## Milestone 4: Dashboard, Alert Management & Smart Alarm
- Home Dashboard with honest monitoring connection status, today's alerts, unacknowledged badge, quick actions, and debug simulator shortcut.
- Alert Management (Acknowledge, Snooze, Resolve, Dismiss, Details).
- `AlertNotificationManager`, `AlertRepetitionScheduler` (WorkManager/Alarm-compliant), `NotificationActionReceiver`.

## Milestone 5: History, Settings, Firebase Sync, FCM & Simulator
- Meeting History & Session Detail with filters.
- Notification Settings & App Settings (Theme, Privacy, Data Retention, Connected Devices, Account Deletion).
- Firestore SyncWorker & `MeetingAlertMessagingService` (FCM).
- Debug-only Event Simulator (10 scenarios).

## Milestone 6: Final QA & Verification
- Unit tests, Room tests, Compose UI tests, Lint, Debug APK build, QA report.
