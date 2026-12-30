# Stage A — Architecture & Screen Inventory

> **Status:** Complete (Read-Only Discovery — No Application Code Modified)  
> **Project Root:** `E:\ANDROID APPS by Awais Abbas\MeetingAlertApp Folder\MeetingAlertApp`  
> **Packages:** `com.meetingalert.app` (prod) / `com.meetingalert.app.staging` (staging)

---

## 1. System Architecture Summary

| Layer | Implementation |
|---|---|
| **UI Toolkit** | Jetpack Compose + Material 3 (`Obsidian & Luminous Iris` theme) |
| **Pattern** | MVVM + Clean Architecture (`presentation` → `domain` → `data`) |
| **DI** | Hilt (`MeetingAlertApp`, `di/Modules.kt`) |
| **Local DB** | Room v3 (`meeting_alert.db`), 8 entities, `MIGRATION_1_2`, `MIGRATION_2_3`, exported schemas `1.json`–`3.json` |
| **Preferences** | DataStore (`UserPreferencesDataStore`) — theme mode, onboarding flag, monitoring status, local dev session, last sync timestamp |
| **Background Work** | WorkManager (`SyncWorker`, `DataRetentionWorker`, `AlertRepetitionScheduler`); custom Hilt initialization (`WorkManagerInitializer` removed in manifest) |
| **Auth & Cloud** | Firebase Auth, Cloud Firestore (user-scoped subcollections), Cloud Functions v2 (`functions/src/index.ts`), FCM (`MeetingAlertMessagingService`) |
| **Notifications** | `AlertNotificationManager`, `NotificationActionReceiver` (`exported="false"`), `AlertRepetitionScheduler` |
| **Permissions** | `INTERNET`, `POST_NOTIFICATIONS` (runtime on Android 13+), `VIBRATE`, `WAKE_LOCK` |
| **Flavors & Isolation** | `prod` (`meetingalertapp`, `USE_FIREBASE_EMULATOR` hard-locked `false`), `staging` (`meetingalertapp-staging`, opt-in `-PuseFirebaseEmulator=true`) |
| **Debug-only Config** | `app/src/debug/AndroidManifest.xml` + `network_security_config.xml` (cleartext allowed only for `10.0.2.2`, `127.0.0.1`, `localhost`) |

### Room Entities (v3)
`UserProfileEntity`, `MeetingProfileEntity`, `KeywordEntity`, `MeetingSessionEntity`, `MentionEventEntity`, `AlertSettingsEntity`, `DeviceEntity`, `PendingSyncEntity`.

### Known Build/Environment Observation (Verified Read-Only)
- `app/build/generated/source/buildConfig/staging/debug/com/meetingalert/app/BuildConfig.java` currently shows `USE_FIREBASE_EMULATOR = false` and `FIREBASE_EMULATOR_HOST = "10.0.2.2"` even after invoking `installStagingDebug "-PuseFirebaseEmulator=true" "-PfirebaseEmulatorHost=127.0.0.1"` (Gradle marked `generateStagingDebugBuildConfig` `UP-TO-DATE`). **Must be fixed/verified before emulator-only QA runs.**
- `app/src/staging/google-services.json` → `meetingalertapp-staging` (`com.meetingalert.app.staging`).
- `app/src/prod/google-services.json` → `meetingalertapp` (`com.meetingalert.app`).

### Cloud Functions (`functions/src/index.ts`)
- `onMentionEventCreated` (Firestore trigger, `retry: true`)
- `onMentionEventUpdated` (Firestore trigger, `retry: true`)
- `recoverPendingDeliveries` (Scheduled every 5 minutes — requires Blaze / Cloud Scheduler in cloud)
- `deleteUserAccountData` (HTTPS Callable — Admin SDK recursive delete + Auth user delete)

---

## 2. Complete Screen Inventory (14 Routes)

| # | Screen | Route (`NavRoute`) | ViewModel | Key Dependencies | Entry / Exit | Permissions / Notes |
|---|---|---|---|---|---|---|
| 1 | **Onboarding** | `onboarding` | `OnboardingViewModel` | `PreferencesRepository` | App start (when `!onboardingCompleted`) → `auth` | Requests `POST_NOTIFICATIONS` on Android 13+; debug-only copy gated by `BuildConfig.DEBUG` |
| 2 | **Sign In** | `auth` | `AuthViewModel` | `AuthRepository`, `UserProfileRepository` | Onboarding / Sign Out → `dashboard`, `auth/register`, `auth/forgot_password` | Shows `LocalDevModeCard` **only** when `BuildConfig.DEBUG` |
| 3 | **Register** | `auth/register` | `AuthViewModel` | `AuthRepository`, `UserProfileRepository` | Sign In → `dashboard`, back to `auth` | Full Name, Email, Create Password + eye/eye-off; recoverable `pendingProfileSetupUser` |
| 4 | **Forgot Password** | `auth/forgot_password` | `AuthViewModel` | `AuthRepository` | Sign In → back to `auth` | Email-only, `Send Reset Link`, anti-enumeration confirmation; emulator info banner in debug emulator mode |
| 5 | **Dashboard** | `dashboard` | `DashboardViewModel` | `AuthRepository`, `UserProfileRepository`, `MeetingProfileRepository`, `MentionEventRepository`, `PreferencesRepository`, `AcknowledgeMentionUseCase`, `AlertNotificationManager`, `AlertRepetitionScheduler` | Auth / bottom tab → `user_profile`, `meeting_profiles`, `alerts`, `notification_settings`, `simulator` (debug only) | Known UI/UX defects: wrong quick-action icons (`Tag` for Alerts, `History` for Alarm), cluttered boxed cards |
| 6 | **Meeting Profiles** | `meeting_profiles` | `MeetingProfilesViewModel` | `AuthRepository`, `MeetingProfileRepository` | Bottom tab / Dashboard → `keywords/{profileId}`, `dashboard` | Create, edit, duplicate, activate/deactivate, enable/disable, delete with confirm dialog |
| 7 | **Keywords** | `keywords/{profileId}` | `KeywordsViewModel` | `MeetingProfileRepository`, `SavedStateHandle` | Meeting Profiles → back | Add, edit, delete, search, duplicate check, category/matching mode/priority/enabled |
| 8 | **Alert Center** | `alerts` | `AlertsViewModel` | `AuthRepository`, `MentionEventRepository`, `Acknowledge/Snooze/Resolve/Dismiss` use cases, `AlertNotificationManager`, `AlertRepetitionScheduler` | Bottom tab / Dashboard / notification deep link → `dashboard`, detail bottom sheet | Status filter chips, acknowledge/snooze/resolve/dismiss actions, detail modal sheet |
| 9 | **Meeting History** | `history` | `HistoryViewModel` | `AuthRepository`, `MeetingSessionRepository` | Bottom tab → `history/{sessionId}`, `dashboard` | `ALL` / `TODAY` / `UNRESOLVED` filter chips + search query |
| 10 | **Session Detail** | `history/{sessionId}` | `SessionDetailViewModel` | `MeetingSessionRepository`, `MentionEventRepository`, `SavedStateHandle` | Meeting History → back | Shows session metadata and associated `MentionEvent` list |
| 11 | **User Profile** | `user_profile` | `UserProfileViewModel` | `AuthRepository`, `UserProfileRepository` | Dashboard avatar / Settings → back | Full name, preferred name, aliases, roll number, employee ID, email; Room + coalesced sync |
| 12 | **Notification Settings** | `notification_settings` | `NotificationSettingsViewModel` | `AuthRepository`, `AlertSettingsRepository`, `AlertNotificationManager` | Dashboard bell / Settings → back | Permission request or test notification; sound/vibration/escalation/quiet hours switches; repeat interval & max repetitions sliders (write churn on drag) |
| 13 | **Settings** | `settings` | `SettingsViewModel` | `AuthRepository`, `PreferencesRepository`, `SessionLifecycleCoordinator`, `DeviceRepository` | Bottom tab → `user_profile`, `notification_settings`, `auth` (on sign-out / delete) | Theme selector (`Light`/`Dark`/`System`), connected devices, sign out, delete account + re-auth dialog |
| 14 | **Event Simulator** *(Debug Only)* | `simulator` | `SimulatorViewModel` | `AuthRepository`, `MeetingProfileRepository`, `MeetingSessionRepository`, `MentionEventRepository`, `AlertSettingsRepository`, `EvaluateCaptionUseCase`, `AlertNotificationManager`, `AlertRepetitionScheduler` | Dashboard (`BuildConfig.DEBUG` only) → back | Route registered inside `if (BuildConfig.DEBUG)` in `MainActivity.kt` |

---

## 3. Non-Screen Components
- **Services:** `MeetingAlertMessagingService` (FCM inbound, token refresh)
- **BroadcastReceivers:** `NotificationActionReceiver` (notification action buttons)
- **Workers:** `SyncWorker` (outbound `PendingSyncEntity` queue), `DataRetentionWorker` (expired session/event pruning)
- **Coordinators / Managers:** `SessionLifecycleCoordinator` (device registration, `ensureUserProfileExists()`, inbound sync start/stop, sign-out/delete cleanup), `FirestoreInboundSyncManager` (snapshot listeners + FK ordering buffers), `SyncConflictResolver` (revision/status conflict resolution)
- **Detection Engine (`domain/detection/DetectionEngine.kt`):** Pure Kotlin rule-based engine (`TextNormalizer`, `ExactMatcher`, `FuzzyMatcher`, `ContextClassifier`, `ConfidenceScorer`, `PriorityEvaluator`, `DuplicateEventDetector`)

---

## 4. State Coverage Observations
- **Loading states:** `MainActivity` shows `LoadingStateView()` until `MainAppState.isReady`; Auth buttons show compact `20.dp` `CircularProgressIndicator`.
- **Empty states:** `EmptyStateCard` exists on Dashboard (recent alerts), Meeting Profiles, Keywords, Alert Center, and History. **Missing:** `SettingsScreen` Connected Devices card shows a blank box when `devices` is empty.
- **Error states:** `AuthErrorMessage` on all 3 auth screens; `ErrorStateBanner` on `SettingsScreen`; snackbar on `UserProfileScreen` & `SimulatorScreen`.
- **Known UI/UX defects (tracked for post-QA polish):**
  - `DashboardScreen`: wrong quick-action icons (`Icons.Outlined.Tag` for Alerts, `Icons.Outlined.History` for Alarm), visually noisy stacked boxes.
  - `SettingsScreen`: full-width `OutlinedButton` stack instead of grouped list rows; ALL-CAPS `ThemeMode` enum chips.
  - `Components.kt`: ALL-CAPS `PriorityBadge` / `AlertStatusChip` labels.
  - `NotificationSettingsScreen`: sliders invoke `updateSettings()` on every `onValueChange` tick.
