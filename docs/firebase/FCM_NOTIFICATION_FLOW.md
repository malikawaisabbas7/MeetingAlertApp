# FCM Notification Flow & Deduplication — Meeting Alert

---

## 1. End-to-End Flow
1. **Detection / Creation:** Device A (or Chrome Extension) writes a `MentionEvent` to `users/{uid}/mentionEvents/{eventId}`.
2. **Validation & Fan-out:** `onMentionEventCreated` validates the event and queries `users/{uid}/devices` for active Android tokens.
3. **Atomic Deduplication:** Before sending to each `deviceId`, the function executes a Firestore transaction on `users/{uid}/mentionEvents/{eventId}/deliveries/{deliveryId}` where:
   `deliveryId = "${eventId}_r${syncRevision}_${notificationKind}_${deviceId}"`.
   Cloud Function retries see the existing `deliveries/{deliveryId}` document and skip re-sending, while legitimate later revisions (e.g., `SNOOZED → ALERTING` or `STATUS_UPDATE`) get a new `syncRevision` and deliver cleanly.
4. **Invalid Token Pruning:** If FCM returns `messaging/registration-token-not-registered` or `messaging/invalid-registration-token`, the function marks the delivery `INVALID_TOKEN` and clears `fcmToken: null, isActiveSession: false` on that device without blocking other devices.

## 2. FCM Data-Only Payloads
- **`MENTION_ALERT`:** `type`, `schemaVersion`, `eventId`, `userId`, `sessionId`, `profileId`, `platform`, `matchedKeyword`, `category`, `priority`, `confidenceScore`, `detectedAtEpochMs`, `syncRevision`.
- **`STATUS_UPDATE`:** `type`, `eventId`, `userId`, `status`, `syncRevision`.

## 3. Android Reception (`MeetingAlertMessagingService`)
- Rejects `isLocalDevSession` and `payloadUserId != currentUser.userId`.
- Deduplicates against Room (`mentionEventDao.getByIdIncludingDeleted(eventId)`): skips if deleted, terminal, or already `ALERTING`.
- Respects `MentionEventEntity` → `MeetingSessionEntity` foreign-key constraint (only inserts into Room if parent session exists; otherwise shows notification and lets `FirestoreInboundSyncManager` sync the session+event cleanly).
- On `STATUS_UPDATE` with non-repeating status, cancels `AlertRepetitionScheduler` and active notification immediately.
