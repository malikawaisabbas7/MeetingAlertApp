# Cloud Functions Architecture — Meeting Alert

> **Runtime:** Node.js 20 LTS (TypeScript, Firebase Functions v2, `firebase-admin` v13).  
> **Location:** `functions/src/` (`index.ts`, `validation.ts`, `notifications.ts`).

---

## 1. Functions Implemented

### 1.1 `onMentionEventCreated`
- **Trigger:** `onDocumentCreated("users/{userId}/mentionEvents/{eventId}")`
- **Validation:** `validateMentionEvent()` checks `isDeleted !== true`, `data.userId === paramUserId`, non-empty `sessionId` and `matchedKeyword`, valid `AlertStatus`, and integer `confidenceScore` in `0..100`.
- **Eligibility:** Skips `source === "ANDROID_SIMULATOR"` and non-alerting statuses.
- **Delivery:** Queries `users/{userId}/devices` (`deviceType == "ANDROID"`, `isDeleted != true`, `isActiveSession != false`, non-empty `fcmToken`), deduplicates atomically via `deliveries/{deliveryId}`, and sends data-only FCM (`priority: "high"`).

### 1.2 `onMentionEventUpdated`
- **Trigger:** `onDocumentUpdated("users/{userId}/mentionEvents/{eventId}")`
- **Eligibility (`evaluateUpdateNotification`):**
  - Unchanged `status` or `isDeleted === true` → no notification.
  - Transition to `DETECTED` or `ALERTING` (e.g., `SNOOZED → ALERTING`) → `MENTION_ALERT`.
  - Transition to `ACKNOWLEDGED`, `RESOLVED`, `DISMISSED`, or `EXPIRED` → `STATUS_UPDATE` (stops alarm repetitions on user's other devices).

### 1.3 `deleteUserAccountData`
- **Trigger:** HTTPS Callable (`onCall`).
- **Authorization:** Requires `request.auth.uid`; operates strictly on `users/${request.auth.uid}`.
- **Cleanup:** Calls `db.recursiveDelete(userDocRef)` (removes `meetingProfiles`, `keywords`, `devices`, `meetingSessions`, `mentionEvents`, `deliveries`, `alertSettings`) and `admin.auth().deleteUser(uid)`.

---

## 2. Deployment & Firebase Plan Requirements
- **Plan:** Cloud Functions v2 requires the Firebase **Blaze (pay-as-you-go)** plan.
- **Deploy (when authorized):** `firebase deploy --only functions,firestore:rules`.
