# FCM Delivery Reliability & State Machine — Meeting Alert

## 1. Recoverable Delivery State Machine (`functions/src/notifications.ts`)
Each delivery attempt is tracked at `users/{userId}/mentionEvents/{eventId}/deliveries/{deliveryId}` where:
`deliveryId = "${eventId}_r${syncRevision}_${notificationKind}_${deviceId}"`.

```text
  (new) ──► SENDING (leaseExpiresAtMs = now + 60s)
               ├──► SENT (FCM accepted; terminal)
               ├──► INVALID_TOKEN (clears device fcmToken; terminal)
               ├──► FAILED (recoverable on retry -> SENDING)
               └──► SENDING (expired lease -> reclaimed -> SENDING)
```

## 2. Guarantees, Direct Eligibility Recovery & Limitations
- **Direct Eligibility Recovery (`recoverStuckDeliveries`):**
  - Instead of scanning all `FAILED` or `SENDING` documents (which could starve overdue records behind >500 unready records), `recoverPendingDeliveries` queries eligible records directly at the Firestore index level:
    - `PENDING`: `where("status", "==", "PENDING")`
    - `FAILED`: `where("status", "==", "FAILED").where("nextRetryAtMs", "<=", now).orderBy("nextRetryAtMs", "asc")`
    - `SENDING`: `where("status", "==", "SENDING").where("leaseExpiresAtMs", "<=", now).orderBy("leaseExpiresAtMs", "asc")`
  - Each query uses cursor pagination (`startAfter(lastDoc)`, `pageSize = 50`, `maxPagesPerStatus = 10`). Because recovered records transition to `SENT`, `PERMANENT_FAILURE`, or a future `nextRetryAtMs > now`, repeated scheduled runs always make forward progress without re-scanning unready records.
- **Atomic Lease Claim:** Prevents concurrent Cloud Function invocations from double-sending while allowing crashed/abandoned `SENDING` claims (past `DELIVERY_LEASE_MS = 60_000`) and `FAILED` deliveries to recover on retry (bounded by `MAX_DELIVERY_ATTEMPTS = 5` → `PERMANENT_FAILURE`).
- **Independent Device Isolation:** An invalid or failing token on Device A does not block delivery to Device B.
- **FCM Acceptance vs. Display:** FCM `messaging.send()` acceptance confirms Google's transport accepted the message, **not** that the user's device was awake or displayed the notification. Android's `FirestoreInboundSyncManager` reconciles the authoritative Firestore state whenever the app is active.

