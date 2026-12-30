# Stage B — Master Test Plan

> **Product:** Meeting Alert (Android)  
> **Environments:**  
> - **Local Staging:** `com.meetingalert.app.staging` + Firebase Local Emulator Suite (`9099`, `8080`, `5001`, UI `4000`)  
> - **Live Spark Staging:** `com.meetingalert.app.staging` + `meetingalertapp-staging` (Auth + Firestore; no deployed Functions on Spark)  
> - **Production (Build Safety Only):** `com.meetingalert.app` — **no destructive tests, no deployment, no real user data**  
> **Primary Physical Device:** `TECNO LD7` (Android 10)

---

## 1. Test Objectives
- Verify every implemented screen, workflow, navigation path, persistence operation, permission flow, and error state.
- Ensure no cross-user data leakage, no local-dev leakage to production, and no data loss during updates/sync/process death.
- Produce honest, evidence-based `PASS` / `FAIL` / `BLOCKED` / `NOT TESTED` / `NOT APPLICABLE` results.

## 2. Test Categories
1. **Smoke (SMK)** — App launch, auth gate, core tabs, crash-free navigation.
2. **Functional (FNC)** — Onboarding, Auth (Sign In / Register / Forgot Password), Dashboard, User Profile, Meeting Profiles, Keywords, Alert Center, History, Settings, Simulator.
3. **End-to-End (E2E)** — Fresh user, auth cycle, password reset, profile + keyword + simulator alert lifecycle, offline recovery.
4. **Regression (REG)** — Stage B/C fixes, Room `@Upsert` cascade preservation, `navigateToTab()` Home/Back fix, Local Dev Mode debug lock.
5. **Navigation (NAV)** — Bottom tabs, nested routes, Home/Back, rapid taps, sign-out back stack, deep links.
6. **UI Behavior (UI)** — Keyboard/IME scrolling, loading indicators, double-submit prevention, dialogs/sheets, empty/error states, Light/Dark/System themes.
7. **Database (DB)** — Room v1→v2→v3 migrations, foreign keys, cascades, `PendingSyncEntity` coalescing, tombstones.
8. **Firebase Integration (FB)** — Auth, Firestore CRUD, rules enforcement, outbound/inbound sync, conflict resolution, Functions triggers & validation.
9. **Permissions (PRM)** — `POST_NOTIFICATIONS` grant/deny/permanent deny/settings revocation on Android 13+ and pre-13 (`TECNO LD7` Android 10).
10. **Notifications (NTF)** — Channels, repetition scheduler, snooze/ack/resolve/dismiss actions, deep links, foreground/background/terminated states.
11. **Background Processing (BG)** — `SyncWorker`, `DataRetentionWorker`, WorkManager constraints, process death recovery.
12. **Error Handling (ERR)** — Offline, slow network, invalid input, Firebase errors, malformed payloads, quarantined sync items.
13. **Security (SEC)** — UID ownership, anti-enumeration password reset, no plaintext password logging/storage, release locks (emulator off, Local Dev Mode off, Simulator off), rules enforcement.
14. **Accessibility (A11Y)** — Content descriptions, touch targets, font scaling, contrast, focus order.
15. **Device Compatibility (DEV)** — `TECNO LD7` (Android 10) physical + Android Emulator coverage when available.

## 3. Entry & Exit Criteria
- **Entry:** Stage A inventory & navigation map approved; `staging` vs `prod` isolation verified.
- **Exit (Staging Approval):** Zero open P0/P1 defects; unit tests, lint, Functions/Emulator tests pass; core physical-device workflows verified on `TECNO LD7`; cloud/Blaze-only tests explicitly marked `BLOCKED`.

## 4. Known Environment Limitations (Mark as `BLOCKED`, Never `PASS`)
- Deployed Cloud Functions (`onMentionEventCreated`, `onMentionEventUpdated`, `deleteUserAccountData`) — Spark plan cannot deploy.
- Cloud Scheduler (`recoverPendingDeliveries` every 5 min) — requires Blaze.
- Live multi-device FCM push delivery between two physical phones — requires deployed Functions + two devices.
- Real Gmail password-reset delivery via **local Auth Emulator** — emulator does not send real emails (only live Spark `meetingalertapp-staging` does).
