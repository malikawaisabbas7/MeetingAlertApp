# FCM & Cloud Functions Design — Meeting Alert

> **Principle:** FCM is a **delivery mechanism** for low-latency mobile wake-up and cross-device status cancellation. Cloud Firestore remains the **source of truth** for event state.

---

## 1. Android FCM Client Lifecycle

### 1.1 Token Registration & Refresh
1. **On Sign-In & App Startup (authenticated Firebase user):**
   - Explicitly call `FirebaseMessaging.getInstance().token.await()` via `SessionLifecycleCoordinator`.
   - Upsert `users/{uid}/devices/{deviceId}` with `fcmToken`, `deviceType = "ANDROID"`, `deviceName`, `appVersion`, and `lastActiveEpochMs`.
2. **On Token Rotation (`MeetingAlertMessagingService.onNewToken`):**
   - If a Firebase user is signed in (`!isLocalDevSession`), immediately update `users/{uid}/devices/{deviceId}` via `DeviceRepository.registerCurrentDevice(uid, token)`.
3. **On Logout / Account Deletion:**
   - Before calling `FirebaseAuth.signOut()`, clear `fcmToken = null` (or delete the device document) in `users/{uid}/devices/{deviceId}` so the logged-out device stops receiving another user's alerts.

### 1.2 Foreground vs. Background & Deduplication
- **Data-only FCM messages** (`notification` block omitted, `android.priority = "high"`): ensures `MeetingAlertMessagingService.onMessageReceived()` executes in **both** foreground and background/doze states.
- **Deduplication (`eventId`):**
  - Before firing `AlertNotificationManager.showMentionAlert()` or incrementing `MeetingSession.mentionCount`, check `eventRepository.getEvent(eventId)`:
    - If `eventId` already exists and its status is terminal (`ACKNOWLEDGED`, `RESOLVED`, `DISMISSED`, `EXPIRED`), **ignore** the push notification.
    - If `eventId` already exists and is `ALERTING`, do not increment `mentionCount` again.
  - Ensure `MeetingSessionEntity(sessionId)` exists (fetch from Firestore or create minimal local session stub) **before** calling `eventDao.upsert()` to avoid `ForeignKey` constraint failure.
  - Inbound FCM writes to Room should **not** re-enqueue `MENTION_EVENT` to `PendingSyncDao` (except when the user later taps Acknowledge/Snooze/Resolve/Dismiss!).

### 1.3 Deep Linking (`MainActivity.kt`)
- `AlertNotificationManager` already attaches `putExtra(EXTRA_EVENT_ID, event.eventId)` to the `MainActivity` `PendingIntent`.
- **Required Enhancement:** `MainActivity` must read `intent?.getStringExtra(AlertNotificationManager.EXTRA_EVENT_ID)` on `onCreate` and `onNewIntent`, and navigate directly to `NavRoute.Alerts` with `selectedEventId` highlighted/opened.

---

## 2. FCM Data Payloads

### 2.1 `MENTION_ALERT` Payload
```json
{
  "type": "MENTION_ALERT",
  "schemaVersion": "1",
  "eventId": "evt_uuid",
  "userId": "firebase_uid",
  "sessionId": "sess_uuid",
  "profileId": "prof_uuid",
  "platform": "GOOGLE_MEET",
  "matchedKeyword": "Awais",
  "category": "DIRECT_REQUEST",
  "priority": "CRITICAL",
  "confidenceScore": "94",
  "captionContext": "Awais, please explain your Android project.",
  "detectedAtEpochMs": "1735000000000"
}
```

### 2.2 `STATUS_UPDATE` Payload (Cross-Device Cancellation)
```json
{
  "type": "STATUS_UPDATE",
  "eventId": "evt_uuid",
  "userId": "firebase_uid",
  "status": "ACKNOWLEDGED",
  "updatedAtEpochMs": "1735000015000"
}
```
When `MeetingAlertMessagingService` receives `STATUS_UPDATE` with a non-repeating status (`ACKNOWLEDGED`, `RESOLVED`, `DISMISSED`, `EXPIRED`), it updates Room and immediately calls `repetitionScheduler.cancelRepetitions(eventId)` and `notificationManager.cancelAlertNotification(eventId)`.

---

## 3. Cloud Functions (Firebase Functions v2, TypeScript)

Recommended workspace: `functions/` at repository root (`firebase init functions`).

### 3.1 `onMentionEventCreated`
- **Trigger:** `onDocumentCreated("users/{userId}/mentionEvents/{eventId}")`
- **Logic:**
  1. Validate `event.userId === context.params.userId`, `event.status` is `DETECTED` or `ALERTING`, and `event.source !== "ANDROID_SIMULATOR"` (avoid pushing simulator test events back as remote FCM unless explicitly requested).
  2. Query `users/{userId}/devices` where `deviceType == "ANDROID"` and `fcmToken != null`.
  3. Send data-only multicast FCM (`priority: "high"`, `ttl: 120s`, `collapseKey: eventId` for deduplication).
  4. Record delivery result under `users/{userId}/mentionEvents/{eventId}/deliveries/{deviceId}`.
  5. If FCM returns `messaging/registration-token-not-registered` or `invalid-registration-token`, clear `fcmToken: null` on that device doc.

### 3.2 `onMentionEventUpdated`
- **Trigger:** `onDocumentUpdated("users/{userId}/mentionEvents/{eventId}")`
- **Logic:**
  1. Compare `before.status` vs `after.status`.
  2. If `after.status` transitioned into `ACKNOWLEDGED | RESOLVED | DISMISSED | EXPIRED`, send `STATUS_UPDATE` data-only FCM to all other Android devices of `userId` (excluding `after.updatedByDeviceId`).

### 3.3 `deleteUserAccountData`
- **Trigger:** `onCall` (authenticated HTTPS callable, `request.auth != null`)
- **Logic:**
  1. Use `request.auth.uid` strictly (never trust a client-passed `uid`).
  2. Run `firebase.firestore().recursiveDelete(db.doc(\`users/${uid}\`))`.
  3. Delete `auth.deleteUser(uid)` (or let client delete Auth after recursive Firestore cleanup succeeds).
