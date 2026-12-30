# Stage B — Test Cases Specification

> **Status Key:** `PASS` | `FAIL` | `BLOCKED` | `NOT TESTED` | `NOT APPLICABLE`  
> *(All physical/live cases are initialized as `NOT TESTED` or `BLOCKED` until actually executed in Phase 3/4.)*

| Test ID | Module | Category | Scenario & Preconditions | Steps | Expected Result | Status |
|---|---|---|---|---|---|---|
| **SMK-01** | App Launch | SMK | Fresh staging install launches without crash | Install `stagingDebug`, launch app | Onboarding appears; no crash in Logcat | NOT TESTED |
| **ONB-01** | Onboarding | FNC | Complete onboarding sequence | Advance through all pages, tap Get Started | Navigates to Sign In (`auth`); flag persisted | NOT TESTED |
| **ONB-02** | Onboarding | REG | Restart after onboarding completed | Force-stop and relaunch | Opens Sign In (or Dashboard if signed in), not Onboarding | NOT TESTED |
| **ONB-03** | Onboarding | SEC | Production copy hides debug simulator & local dev mode | Inspect `prodRelease`/`prodDebug` code & strings | Neither "debug simulator" nor "local development mode" appears in prod | NOT TESTED |
| **AUTH-01** | Sign In | FNC | Valid credentials | Enter valid email/password, tap Sign In | Authenticates via Firebase, clears password, navigates to Dashboard | NOT TESTED |
| **AUTH-02** | Sign In | FNC | Invalid email / short password | Enter `bad` / `123`, tap Sign In | Field errors shown; repository not called | PASS (Unit: `AuthViewModelTest`) |
| **AUTH-03** | Sign In | ERR | Incorrect password / unknown user | Submit wrong password | Mapped safe error shown; no account enumeration | PASS (Unit: `AuthViewModelTest`) |
| **AUTH-04** | Sign In | UI | Password visibility toggle | Type password, toggle eye / eye-off | Text masked/revealed without clearing input | PASS (Unit: `AuthViewModelTest`) |
| **AUTH-05** | Register | FNC | Valid Full Name, Email, Password | Fill all fields, tap Create Account | Auth account created, `displayName` set, `UserProfile` saved with Firebase UID | PASS (Unit: `AuthViewModelTest`) |
| **AUTH-06** | Register | ERR | Partial failure (Auth OK, profile save fails) | Simulate profile save failure, then retry | Shows Retry Setup, keeps same UID, does NOT recreate or delete Auth account | PASS (Unit: `AuthViewModelTest`) |
| **AUTH-07** | Register | REG | Process death recovery after Auth succeeds | Kill app with missing Room `UserProfile`, relaunch | `SessionLifecycleCoordinator` upserts profile with same UID + enqueues sync | PASS (Unit: `SessionLifecycleAndAuthTest`) |
| **AUTH-08** | Forgot Pwd | SEC | Existing vs unknown email confirmation | Request reset for both emails | Identical anti-enumeration confirmation shown; no password field on screen | PASS (Unit: `AuthViewModelTest`) |
| **AUTH-09** | Forgot Pwd | E2E | Live staging reset email → new password → old rejected | Send reset on live `meetingalertapp-staging`, submit new pwd on web link, test both pwds | New password accepted; old password rejected | NOT TESTED |
| **AUTH-10** | Auth | SEC | Local Dev Mode locked in release | Verify `AuthScreen`, `AuthViewModel`, `AuthRepositoryImpl` | Gated by `BuildConfig.DEBUG` in all 3 layers | PASS (Code + `prodDebug` build) |
| **NAV-01** | Navigation | NAV | Dashboard → Active Profile → Set Up → Profiles → Home | Tap Set Up, switch tabs, tap Home | Home shows `Dashboard`, never restores `MeetingProfiles` | NOT TESTED |
| **NAV-02** | Navigation | NAV | System Back from every top-level tab | Visit Profiles, Alerts, History, Settings; press Back | Returns to `Dashboard` cleanly | NOT TESTED |
| **NAV-03** | Navigation | NAV | Back after Sign Out | Sign Out from Settings, press Back | Does not return to Settings or Dashboard | NOT TESTED |
| **NAV-04** | Navigation | SEC | Simulator route absent in prod | Inspect `MainActivity.kt` `if (BuildConfig.DEBUG)` | `simulator` route only registered in debug builds | NOT TESTED |
| **DASH-01** | Dashboard | FNC | Greeting, active profile, metrics, recent alerts | Load Dashboard with active profile & events | Real Room/Flow counts & greeting shown; no fake extension "connected" state | NOT TESTED |
| **DASH-02** | Dashboard | UI | Quick action icons & labels | Inspect Dashboard chips | Flagged defect: `Tag` used for Alerts, `History` for Alarm | FAIL (Defect logged — Stage A) |
| **PROF-01** | User Profile | FNC | Edit & persist name, aliases, roll number | Update fields, tap Save, restart app | Persisted in Room with same Firebase UID; sync enqueued | NOT TESTED |
| **MPR-01** | Meeting Profiles | FNC | Create, edit, activate, duplicate, delete profile | Run full CRUD on test profile | Updates reflect on Dashboard; confirm dialog guards delete | NOT TESTED |
| **MPR-02** | Meeting Profiles | DB | `@Upsert` preserves child keywords on profile update | Update profile with existing keywords | Zero keywords deleted via cascade | NOT TESTED |
| **KW-01** | Keywords | FNC | Add, search, duplicate check, edit, toggle, delete | Run full keyword workflow | Duplicates blocked; edits affect only target profile | NOT TESTED |
| **DET-01** | Detection Engine | FNC | Exact, fuzzy, context, confidence, priority, dedupe | Run `DetectionEngineTest` | Rules match documented thresholds | NOT TESTED (Re-run in Phase 3) |
| **ALT-01** | Alert Center | FNC | Acknowledge, Snooze, Resolve, Dismiss transitions | Generate test events via Simulator, exercise actions | Valid transitions persist; terminal states don't revert | NOT TESTED |
| **ALT-02** | Alert Center | UI | Detail sheet explanation | Tap alert card | Shows keyword, context, confidence, priority, timestamp, reason | NOT TESTED |
| **HIST-01** | History | FNC | `ALL` / `TODAY` / `UNRESOLVED` filters & search | Generate sessions, toggle filters, search | Correct sessions filtered; session detail lists events | NOT TESTED |
| **NSET-01** | Notif Settings | FNC | Toggle sound/vibration/escalation/quiet hours + sliders | Adjust controls, restart app | Settings persisted; check slider write churn | NOT TESTED |
| **SET-01** | Settings | FNC | Light / Dark / System theme persistence | Switch themes, force-stop, relaunch | Selected theme persists cleanly | NOT TESTED |
| **SET-02** | Settings | UI | Connected Devices empty state | Open Settings with no synced devices | Flagged defect: blank card box when list is empty | FAIL (Defect logged — Stage A) |
| **DB-01** | Database | DB | Room v1→v2→v3 non-destructive migration | Run `DatabaseMigrationTest` on device/emulator | All rows preserved across upgrades | NOT TESTED |
| **SYNC-01** | Sync | FB | Outbound coalescing, retry, quarantine, UID isolation | Run `OutboundSyncHardeningTest` | Failed records preserved; local-dev blocked from cloud | NOT TESTED (Re-run in Phase 3) |
| **SYNC-02** | Sync | FB | Inbound conflict resolution & tombstones | Run `InboundSyncAndConflictTest` | Stale remote never overwrites newer local/terminal alert | NOT TESTED (Re-run in Phase 3) |
| **FB-01** | Backend | FB | Firestore rules & Cloud Functions validation | Run `firebase emulators:exec ... "npm --prefix functions test"` | 14/14 emulator tests pass | NOT TESTED (Re-run in Phase 3) |
| **FCM-01** | Notifications | NTF | Live cross-device FCM push & scheduled recovery | Trigger event on Device A, receive on Device B | Push arrives on Device B | BLOCKED (Requires Blaze + deployed Functions) |
| **DEL-01** | Account Delete | FB | Live callable recursive delete + Auth delete | Run with disposable staging account | Cloud & local data removed | BLOCKED (Requires deployed `deleteUserAccountData` on Blaze) |
| **BUILD-01** | Build Safety | SEC | `stagingDebug` & `prodDebug` build/test/lint | Run Gradle test/lint/assemble on both flavors | Zero failures; `prod` hard-locked off emulator | NOT TESTED (Re-run in Phase 7) |
| **BUILD-02** | Emulator Wiring | ERR | Verify `-PuseFirebaseEmulator=true` actually updates `BuildConfig` | Build with flag and inspect generated `BuildConfig.java` | `USE_FIREBASE_EMULATOR = true` (currently stuck `false`!) | FAIL (Defect discovered in Stage A) |
