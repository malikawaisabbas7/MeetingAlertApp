# FCM Retry & Lease Recovery Verification — Meeting Alert

## 1. Stage 6 Audit Answers (Code Evidence)
1. **What initiated a retry after `FAILED` in Stage 6?** Nothing—`dispatchEventNotifications` returned normally without throwing. **Fixed in Stage 6.1:** added `throwOnTransientFailure = true` on `onMentionEventCreated`/`onMentionEventUpdated` (with `retry: true`) AND scheduled `recoverPendingDeliveries` (`onSchedule("every 5 minutes")`).
2. **What initiates recovery after `SENDING` lease expires?** `recoverPendingDeliveries` calls `recoverStuckDeliveries()` which queries `collectionGroup("deliveries").where("status", "in", ["PENDING", "FAILED", "SENDING"])`.
3. **Can an abandoned delivery remain stuck indefinitely?** No—expired `SENDING` leases (`now >= leaseExpiresAtMs`) are reclaimed and bounded by `MAX_DELIVERY_ATTEMPTS = 5` → `PERMANENT_FAILURE`.
4. **Does a successfully returned Firestore trigger prevent automatic retry?** Yes—throwing on transient failure when `retry: true` is set enables trigger-level retry, backed up by `recoverPendingDeliveries`.
5. **Are concurrent recovery attempts safe?** Yes—`db.runTransaction` atomically checks `status === "SENDING" && now < existingLease`.
6. **Can multiple devices be processed independently?** Yes—each `deviceId` has its own `deliveries/{deliveryId}` doc and `try/catch`.

## 2. Verification Status & Delivery Guarantees
- **Implemented:** `functions/src/notifications.ts`, `functions/src/index.ts`.
- **Automated Test Passed:** `delivery_emulator.test.ts` (4/4 against Firestore Emulator + `MessagingAdapter`, including concurrent `Promise.all` recovery and `PERMANENT_FAILURE` bound).
- **Important Limitation:** Cloud Functions trigger retries (`retry: true`) and scheduled recovery (`recoverPendingDeliveries` every 5 minutes) are complementary reliability mechanisms—they do **not** guarantee exactly-once delivery, and FCM acceptance (`messaging.send()` resolving) does **not** prove the Android device displayed the notification.
- **Requires Staging Deployment:** Cloud Scheduler `every 5 minutes` + collection-group single-field index exemption on `deliveries.status` in Firebase Console.
