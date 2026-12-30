import assert from "node:assert/strict";
import test, { after, before } from "node:test";
import * as admin from "firebase-admin";
import {
  DELIVERY_LEASE_MS,
  dispatchEventNotifications,
  MAX_DELIVERY_ATTEMPTS,
  MessagingAdapter,
  recoverStuckDeliveries,
} from "../src/notifications";
import { validateMentionEvent } from "../src/validation";

const FIRESTORE_EMULATOR_HOST = process.env.FIRESTORE_EMULATOR_HOST;

if (!FIRESTORE_EMULATOR_HOST) {
  test(
    "Cloud Functions delivery state machine Emulator tests skipped (FIRESTORE_EMULATOR_HOST not set)",
    { skip: "Run via firebase emulators:exec" },
    () => {}
  );
} else {
  let app: admin.app.App;
  let db: admin.firestore.Firestore;

  before(() => {
    app = admin.initializeApp({ projectId: "demo-no-project" }, "delivery-test");
    db = app.firestore();
  });

  after(async () => {
    await db.terminate();
    await app.delete();
  });

  const baseEvent = {
    eventId: "evt_100",
    userId: "userA",
    sessionId: "sess_1",
    profileId: "prof_1",
    platform: "GOOGLE_MEET",
    matchedKeyword: "Awais",
    category: "DIRECT_REQUEST",
    priority: "CRITICAL",
    confidenceScore: 96,
    status: "ALERTING" as const,
    source: "CHROME_EXTENSION",
    syncRevision: 1,
    detectedAtEpochMs: 1_700_000_000_000,
  };

  test("delivers to valid device, records SENT, and skips duplicate retry", async () => {
    const uid = `userA_deliv1_${Date.now()}`;
    const ev = { ...baseEvent, userId: uid };
    await db.doc(`users/${uid}/devices/dev1`).set({
      deviceId: "dev1",
      userId: uid,
      deviceType: "ANDROID",
      fcmToken: "tok_valid_1",
      isActiveSession: true,
    });

    let sendCalls = 0;
    const mockMessaging: MessagingAdapter = {
      async send() {
        sendCalls++;
        return "msg_1";
      },
    };

    const first = await dispatchEventNotifications(db, mockMessaging, ev, "MENTION_ALERT");
    assert.deepEqual(first, { sent: 1, skippedDuplicates: 0, failed: 0 });
    assert.equal(sendCalls, 1);

    const deliveryDoc = await db
      .doc(`users/${uid}/mentionEvents/evt_100/deliveries/evt_100_r1_MENTION_ALERT_dev1`)
      .get();
    assert.equal(deliveryDoc.data()?.status, "SENT");

    // Duplicate trigger execution must skip SENT
    const second = await dispatchEventNotifications(db, mockMessaging, ev, "MENTION_ALERT");
    assert.deepEqual(second, { sent: 0, skippedDuplicates: 1, failed: 0 });
    assert.equal(sendCalls, 1);
  });

  test("recovers from FAILED delivery and from expired SENDING lease", async () => {
    const uid = `userA_deliv2_${Date.now()}`;
    const ev = { ...baseEvent, userId: uid };
    await db.doc(`users/${uid}/devices/dev1`).set({
      deviceId: "dev1",
      userId: uid,
      deviceType: "ANDROID",
      fcmToken: "tok_valid_1",
      isActiveSession: true,
    });

    let shouldFail = true;
    let sendCalls = 0;
    const flakyMessaging: MessagingAdapter = {
      async send() {
        sendCalls++;
        if (shouldFail) throw { code: "messaging/internal-error" };
        return "msg_ok";
      },
    };

    const resFail = await dispatchEventNotifications(db, flakyMessaging, ev, "MENTION_ALERT");
    assert.deepEqual(resFail, { sent: 0, skippedDuplicates: 0, failed: 1 });

    shouldFail = false;
    const resRecover = await dispatchEventNotifications(db, flakyMessaging, ev, "MENTION_ALERT");
    assert.deepEqual(resRecover, { sent: 1, skippedDuplicates: 0, failed: 0 });
    assert.equal(sendCalls, 2);

    const evt2 = { ...ev, eventId: "evt_200" };
    await db
      .doc(`users/${uid}/mentionEvents/evt_200/deliveries/evt_200_r1_MENTION_ALERT_dev1`)
      .set({
        status: "SENDING",
        attemptCount: 1,
        leaseExpiresAtMs: 1000,
      });

    const activeLease = await dispatchEventNotifications(db, flakyMessaging, evt2, "MENTION_ALERT", () => 500);
    assert.deepEqual(activeLease, { sent: 0, skippedDuplicates: 1, failed: 0 });

    const expiredLease = await dispatchEventNotifications(
      db,
      flakyMessaging,
      evt2,
      "MENTION_ALERT",
      () => 1000 + DELIVERY_LEASE_MS
    );
    assert.deepEqual(expiredLease, { sent: 1, skippedDuplicates: 0, failed: 0 });
  });

  test("invalid token is cleaned up without blocking delivery to second device", async () => {
    const uid = `userA_deliv3_${Date.now()}`;
    const ev = { ...baseEvent, userId: uid };
    await db.doc(`users/${uid}/devices/devBad`).set({
      deviceId: "devBad",
      userId: uid,
      deviceType: "ANDROID",
      fcmToken: "tok_expired",
      isActiveSession: true,
    });
    await db.doc(`users/${uid}/devices/devGood`).set({
      deviceId: "devGood",
      userId: uid,
      deviceType: "ANDROID",
      fcmToken: "tok_good",
      isActiveSession: true,
    });

    const partialMessaging: MessagingAdapter = {
      async send(msg) {
        if (msg.token === "tok_expired") {
          throw { code: "messaging/registration-token-not-registered" };
        }
        return "msg_good";
      },
    };

    const res = await dispatchEventNotifications(db, partialMessaging, ev, "MENTION_ALERT");
    assert.deepEqual(res, { sent: 1, skippedDuplicates: 0, failed: 0 });

    const badDev = await db.doc(`users/${uid}/devices/devBad`).get();
    assert.equal(badDev.data()?.fcmToken, null);
    assert.equal(badDev.data()?.isActiveSession, false);

    const invalidOwner = validateMentionEvent("userB", "evt_100", ev);
    assert.equal(invalidOwner.valid, false);
  });

  test("recoverStuckDeliveries recovers FAILED and expired SENDING leases without new event updates, and bounds attempts", async () => {
    const uid = "userRec";
    await db.doc(`users/${uid}/devices/dev1`).set({
      deviceId: "dev1",
      userId: uid,
      deviceType: "ANDROID",
      fcmToken: "tok_rec_1",
      isActiveSession: true,
    });

    let shouldFail = true;
    let sendCalls = 0;
    const adapter: MessagingAdapter = {
      async send() {
        sendCalls++;
        if (shouldFail) throw { code: "messaging/internal-error" };
        return "msg_rec";
      },
    };

    const recEvent = { ...baseEvent, eventId: "evt_rec_1", userId: uid };
    await assert.rejects(
      () => dispatchEventNotifications(db, adapter, recEvent, "MENTION_ALERT", () => 10_000, true),
      /Transient FCM delivery failure/
    );
    assert.equal(sendCalls, 1);

    const tooEarly = await recoverStuckDeliveries(db, adapter, () => 11_000);
    assert.equal(tooEarly.recovered, 0);
    assert.equal(sendCalls, 1);

    shouldFail = false;
    const recovered = await recoverStuckDeliveries(db, adapter, () => 60_000);
    assert.equal(recovered.recovered, 1);
    assert.equal(sendCalls, 2);

    await db.doc(`users/${uid}/mentionEvents/evt_conc/deliveries/evt_conc_r1_MENTION_ALERT_dev1`).set({
      deliveryId: "evt_conc_r1_MENTION_ALERT_dev1",
      userId: uid,
      deviceId: "dev1",
      notificationKind: "MENTION_ALERT",
      syncRevision: 1,
      payload: { type: "MENTION_ALERT", eventId: "evt_conc" },
      status: "SENDING",
      attemptCount: 1,
      leaseExpiresAtMs: 5_000,
    });

    let concCalls = 0;
    const slowAdapter: MessagingAdapter = {
      async send() {
        concCalls++;
        return "msg_conc";
      },
    };
    const [r1, r2] = await Promise.all([
      recoverStuckDeliveries(db, slowAdapter, () => 10_000 + DELIVERY_LEASE_MS),
      recoverStuckDeliveries(db, slowAdapter, () => 10_000 + DELIVERY_LEASE_MS),
    ]);
    assert.equal(r1.recovered + r2.recovered, 1);
    assert.equal(concCalls, 1);

    await db.doc(`users/${uid}/mentionEvents/evt_max/deliveries/evt_max_r1_MENTION_ALERT_dev1`).set({
      deliveryId: "evt_max_r1_MENTION_ALERT_dev1",
      userId: uid,
      deviceId: "dev1",
      notificationKind: "MENTION_ALERT",
      syncRevision: 1,
      payload: { type: "MENTION_ALERT", eventId: "evt_max" },
      status: "FAILED",
      attemptCount: MAX_DELIVERY_ATTEMPTS,
      nextRetryAtMs: 1_000,
    });
    const bounded = await recoverStuckDeliveries(db, slowAdapter, () => 50_000);
    assert.equal(bounded.recovered, 0);
    const maxDoc = await db.doc(`users/${uid}/mentionEvents/evt_max/deliveries/evt_max_r1_MENTION_ALERT_dev1`).get();
    assert.equal(maxDoc.data()?.status, "PERMANENT_FAILURE");

    // Pagination fairness: 2 unready FAILED docs must not starve a 3rd overdue FAILED doc when pageSize=2
    for (const [id, nextRetry] of [
      ["evt_fair_1", 999_999],
      ["evt_fair_2", 999_999],
      ["evt_fair_3", 1_000],
    ] as const) {
      await db.doc(`users/${uid}/mentionEvents/${id}/deliveries/${id}_r1_MENTION_ALERT_dev1`).set({
        deliveryId: `${id}_r1_MENTION_ALERT_dev1`,
        userId: uid,
        deviceId: "dev1",
        notificationKind: "MENTION_ALERT",
        syncRevision: 1,
        payload: { type: "MENTION_ALERT", eventId: id },
        status: "FAILED",
        attemptCount: 1,
        nextRetryAtMs: nextRetry,
      });
    }
    const fairRes = await recoverStuckDeliveries(db, slowAdapter, () => 50_000, 2, 10);
    assert.equal(fairRes.recovered, 1);
    const fair3 = await db.doc(`users/${uid}/mentionEvents/evt_fair_3/deliveries/evt_fair_3_r1_MENTION_ALERT_dev1`).get();
    assert.equal(fair3.data()?.status, "SENT");
  });

  test("505+ unready FAILED records do not starve overdue FAILED or expired SENDING records, and repeated runs make progress without duplicates", async () => {
    const uid = "userStarve";
    await db.doc(`users/${uid}/devices/dev1`).set({
      deviceId: "dev1",
      userId: uid,
      deviceType: "ANDROID",
      fcmToken: "tok_starve_1",
      isActiveSession: true,
    });

    // Seed 505 unready FAILED docs (> 500 default scan limit) using bulk batches
    let batch = db.batch();
    let count = 0;
    for (let i = 0; i < 505; i++) {
      const id = `evt_unready_${String(i).padStart(4, "0")}`;
      const ref = db.doc(`users/${uid}/mentionEvents/${id}/deliveries/${id}_r1_MENTION_ALERT_dev1`);
      batch.set(ref, {
        deliveryId: `${id}_r1_MENTION_ALERT_dev1`,
        userId: uid,
        deviceId: "dev1",
        notificationKind: "MENTION_ALERT",
        syncRevision: 1,
        payload: { type: "MENTION_ALERT", eventId: id },
        status: "FAILED",
        attemptCount: 1,
        nextRetryAtMs: 9_999_999 + i,
      });
      count++;
      if (count % 450 === 0) {
        await batch.commit();
        batch = db.batch();
      }
    }
    await batch.commit();

    // Seed 3 overdue FAILED docs and 1 expired SENDING lease
    for (const id of ["evt_due_1", "evt_due_2", "evt_due_3"]) {
      await db.doc(`users/${uid}/mentionEvents/${id}/deliveries/${id}_r1_MENTION_ALERT_dev1`).set({
        deliveryId: `${id}_r1_MENTION_ALERT_dev1`,
        userId: uid,
        deviceId: "dev1",
        notificationKind: "MENTION_ALERT",
        syncRevision: 1,
        payload: { type: "MENTION_ALERT", eventId: id },
        status: "FAILED",
        attemptCount: 1,
        nextRetryAtMs: 1_000,
      });
    }
    await db.doc(`users/${uid}/mentionEvents/evt_exp_1/deliveries/evt_exp_1_r1_MENTION_ALERT_dev1`).set({
      deliveryId: "evt_exp_1_r1_MENTION_ALERT_dev1",
      userId: uid,
      deviceId: "dev1",
      notificationKind: "MENTION_ALERT",
      syncRevision: 1,
      payload: { type: "MENTION_ALERT", eventId: "evt_exp_1" },
      status: "SENDING",
      attemptCount: 1,
      leaseExpiresAtMs: 2_000,
    });

    const sentEvents: string[] = [];
    const adapter: MessagingAdapter = {
      async send(msg) {
        sentEvents.push(msg.data?.eventId ?? "unknown");
        return `msg_${sentEvents.length}`;
      },
    };

    // Pass 1 with pageSize=2, maxPagesPerStatus=1 -> recovers 2 overdue FAILED + 1 expired SENDING = 3
    const run1 = await recoverStuckDeliveries(db, adapter, () => 50_000, 2, 1);
    assert.equal(run1.recovered, 3);

    // Pass 2 makes progress on the remaining overdue FAILED doc (evt_due_3) without re-sending already SENT docs
    const run2 = await recoverStuckDeliveries(db, adapter, () => 50_000, 2, 1);
    assert.equal(run2.recovered, 1);
    assert.equal(sentEvents.length, 4);
    assert.equal(new Set(sentEvents).size, 4);

    // Pass 3 finds 0 remaining eligible docs (the 505 unready docs are skipped at index level)
    const run3 = await recoverStuckDeliveries(db, adapter, () => 50_000);
    assert.equal(run3.recovered, 0);
    assert.equal(sentEvents.length, 4);
  });
}
