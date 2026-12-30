# Stage B — Requirements Traceability Matrix

| Feature / Module | Implemented Component(s) | Mapped Test ID(s) | Coverage Status |
|---|---|---|---|
| Fresh Launch & Onboarding | `OnboardingScreen`, `OnboardingViewModel` | `SMK-01`, `ONB-01`, `ONB-02`, `ONB-03` | Mapped |
| Sign In | `SignInScreen`, `AuthViewModel`, `AuthRepositoryImpl` | `AUTH-01`, `AUTH-02`, `AUTH-03`, `AUTH-04`, `AUTH-10` | Mapped |
| Register & Recoverable Profile Init | `RegisterScreen`, `AuthViewModel`, `SessionLifecycleCoordinator` | `AUTH-05`, `AUTH-06`, `AUTH-07` | Mapped |
| Forgot Password (Reset Link) | `ForgotPasswordScreen`, `AuthViewModel`, `AuthRepositoryImpl` | `AUTH-08`, `AUTH-09` | Mapped |
| Session Lifecycle & UID Isolation | `SessionLifecycleCoordinator`, `MainViewModel` | `AUTH-07`, `AUTH-10`, `SYNC-01`, `NAV-03` | Mapped |
| Dashboard | `DashboardScreen`, `DashboardViewModel` | `DASH-01`, `DASH-02`, `NAV-01` | Mapped |
| User Profile | `UserProfileScreen`, `UserProfileViewModel`, `UserProfileRepositoryImpl` | `PROF-01` | Mapped |
| Meeting Profiles CRUD & Activation | `MeetingProfilesScreen`, `MeetingProfilesViewModel` | `MPR-01`, `MPR-02`, `NAV-01`, `NAV-02` | Mapped |
| Keywords Management | `KeywordsScreen`, `KeywordsViewModel` | `KW-01` | Mapped |
| Caption Detection Engine | `DetectionEngine.kt` | `DET-01` | Mapped |
| Alert Center & Event Lifecycle | `AlertsScreen`, `AlertsViewModel`, Use Cases | `ALT-01`, `ALT-02` | Mapped |
| Meeting History & Session Detail | `HistoryScreen`, `SessionDetailScreen` | `HIST-01` | Mapped |
| Notification Settings & Permissions | `NotificationSettingsScreen`, `AlertNotificationManager` | `NSET-01` | Mapped |
| General Settings & Theme Persistence | `SettingsScreen`, `SettingsViewModel`, `UserPreferencesDataStore` | `SET-01`, `SET-02` | Mapped |
| Event Simulator (Debug Only) | `SimulatorScreen`, `MainActivity` (`if (BuildConfig.DEBUG)`) | `NAV-04` | Mapped |
| Room DB & Migrations (v1→v3) | `MeetingAlertDatabase`, `Daos`, `Entities` | `DB-01`, `MPR-02` | Mapped |
| Outbound / Inbound Sync & Conflicts | `SyncWorker`, `FirestoreInboundSyncManager`, `SyncConflictResolver` | `SYNC-01`, `SYNC-02` | Mapped |
| Firestore Rules & Cloud Functions | `firestore.rules`, `functions/src/*` | `FB-01`, `FCM-01`, `DEL-01` | Mapped (Cloud tests `BLOCKED` on Spark) |
| Build & Emulator Isolation | `app/build.gradle.kts`, `FirebaseEmulatorConfig` | `BUILD-01`, `BUILD-02` | Mapped |
| Future Chrome Extension | Not implemented (documented only) | N/A | Excluded from Android pass |
