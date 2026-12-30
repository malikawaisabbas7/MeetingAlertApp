# Firebase Architecture Blueprint — Meeting Alert

> **Status:** Proposed Blueprint (Phase 1 Audit). Implementation begins only after approval.

---

## 1. Core Architectural Principle

**Room is the local UI source of truth; Firestore is the synchronized cloud state; FCM is the low-latency notification wake-up channel; Cloud Functions handle trusted server-side triggers and cleanup.**

```
┌─────────────────────────────────────────────────────────────────────────┐
│                        ANDROID APPLICATION                              │
│                                                                         │
│  Presentation (Compose + ViewModels)                                    │
│        │ observes Flows                                                 │
│        ▼                                                                │
│  Domain (UseCases + Repository Interfaces + CaptionDetectionEngine)     │
│        │                                                                │
│        ▼                                                                │
│  Data Layer (Offline-First Repositories)                                │
│    ├── Room DB (UI Source of Truth + PendingSync Outbox)                │
│    ├── DataStore (Theme, Onboarding, Sync Cursor, Local Dev Fallback)   │
│    ├── SyncEngine                                                       │
│    │     ├── Outbound: PendingSyncDao ──► SyncWorker ──► Firestore      │
│    │     └── Inbound:  Firestore Listeners ──► Room (no re-enqueue)     │
│    └── FCM: MeetingAlertMessagingService ──► Notification + Room Upsert │
└───────────────────────────────┬───────────────────────▲─────────────────┘
                                │ HTTPS / gRPC          │ FCM Push
                                ▼                       │
┌─────────────────────────────────────────────────────────────────────────┐
│                      FIREBASE CLOUD BACKEND                             │
│                                                                         │
│  ├── Firebase Authentication (Email/Password, Session, UID Isolation)   │
│  ├── Cloud Firestore (User-Scoped Collections + Security Rules)         │
│  ├── Cloud Functions (v2)                                               │
│  │     ├── onMentionEventCreated ──► Fan-out FCM to users/{uid}/devices │
│  │     ├── onMentionEventUpdated ──► Cross-device STATUS_UPDATE FCM     │
│  │     └── deleteUserAccountData ──► Recursive user data cleanup        │
│  └── Firebase Cloud Messaging (Data-only high-priority payloads)        │
└─────────────────────────────────────────────────────────────────────────┘
```

---

## 2. Module Responsibilities

### 2.1 Firebase Authentication (`AuthRepositoryImpl`)
- **Supported Flows:** Email registration, email login, password reset, logout, session persistence (`AuthStateListener`), account deletion, and existing `signInLocalDev` (strictly for offline/unconfigured dev testing — **never** attempts Firestore writes).
- **Session Lifecycle Hooks (`SessionLifecycleCoordinator` — proposed):**
  - **On Firebase Sign-In / App Start with active Firebase user:**
    1. Fetch current FCM token (`FirebaseMessaging.getInstance().token`) and upsert `users/{uid}/devices/{deviceId}`.
    2. Start `FirestoreInboundSyncManager` snapshot listeners scoped to `uid`.
    3. Trigger `SyncWorker.enqueue()` to flush any queued `uid` mutations.
  - **On Sign-Out:**
    1. Stop `FirestoreInboundSyncManager` listeners immediately.
    2. Remove/clear `fcmToken` on `users/{uid}/devices/{deviceId}` (best-effort while still authenticated, before `auth.signOut()`).
    3. Cancel active `SyncWorker` work for `uid` and clear user-scoped local caches if switching accounts.

### 2.2 Cloud Firestore
- Stores user-scoped configuration (`users/{uid}`, `meetingProfiles`, `keywords`, `alertSettings`, `devices`) and activity (`meetingSessions`, `mentionEvents`).
- **Never** replaces Room for UI queries; instead, Firestore snapshot listeners feed `FirestoreInboundSyncManager`, which reconciles changes into Room.

### 2.3 Firebase Cloud Messaging (FCM)
- Delivers **data-only** messages (`message.data`) so `MeetingAlertMessagingService.onMessageReceived()` runs consistently in both foreground and background.
- Handles two message types:
  1. `MENTION_ALERT`: New mention event created by Chrome Extension or another source.
  2. `STATUS_UPDATE`: Alert acknowledged/snoozed/resolved/dismissed on another device (stops local alarm repetitions immediately).

### 2.4 Cloud Functions (Node.js / TypeScript, 2nd Gen)
- `onMentionEventCreated`: Triggered on `users/{userId}/mentionEvents/{eventId}` creation; reads `users/{userId}/devices`, sends data-only FCM to active Android tokens, logs delivery status under `deliveries/{deliveryId}`, and prunes invalid/unregistered tokens (`messaging/registration-token-not-registered`).
- `onMentionEventUpdated`: Triggered when `status` transitions to a terminal/non-repeating state (`ACKNOWLEDGED`, `RESOLVED`, `DISMISSED`, `EXPIRED`); broadcasts `STATUS_UPDATE` FCM to user's other devices so alarm repetitions stop everywhere.
- `deleteUserAccountData` (Callable HTTPS Function): Recursively deletes all Firestore subcollections under `users/{userId}` and deletes the Firebase Auth user or completes cleanup after client re-authentication.

---

## 3. Dependency Injection Updates (Proposed)

Add `FirebaseModule` in `di/Modules.kt` (or `di/FirebaseModule.kt`) while preserving `FirebaseAvailability` for safe test/unconfigured-environment fallback:
- `@Provides @Singleton fun provideFirebaseAuth(availability: FirebaseAvailability): FirebaseAuth?`
- `@Provides @Singleton fun provideFirebaseFirestore(availability: FirebaseAvailability): FirebaseFirestore?`
- `@Provides @Singleton fun provideFirebaseMessaging(availability: FirebaseAvailability): FirebaseMessaging?`

---

## 4. Offline-First & Local-Dev Guarantees

1. **Zero Internet Dependency for Core Alerts:** Local event generation (Simulator, future local triggers), Room persistence, `AlertNotificationManager`, and `AlertRepetitionScheduler` operate 100% offline.
2. **Local Dev Session Isolation:** When `user.isLocalDevSession == true`, `SyncWorker` must **not** push `local_*` user records to Firestore, and `FirestoreInboundSyncManager` must remain idle.
3. **No Silent Data Loss:** Pending outbound records are never dropped for transient network/auth errors; they remain in `pending_sync` until synced or explicitly cleared on account deletion.
