import assert from "node:assert/strict";
import test from "node:test";
import {
  buildDeliveryId,
  evaluateUpdateNotification,
  validateMentionEvent,
} from "../src/validation";

test("validateMentionEvent accepts valid event for matching owner", () => {
  const res = validateMentionEvent("userA", "evt1", {
    eventId: "evt1",
    userId: "userA",
    sessionId: "sess1",
    matchedKeyword: "Awais",
    confidenceScore: 95,
    status: "ALERTING",
    priority: "CRITICAL",
    syncRevision: 2,
  });
  assert.equal(res.valid, true);
  if (res.valid) {
    assert.equal(res.event.userId, "userA");
    assert.equal(res.event.confidenceScore, 95);
  }
});

test("validateMentionEvent rejects UID mismatch, soft-deleted, invalid status, and invalid confidence", () => {
  assert.equal(
    validateMentionEvent("userA", "evt1", {
      userId: "userB",
      sessionId: "s1",
      matchedKeyword: "Awais",
      confidenceScore: 90,
      status: "ALERTING",
    }).valid,
    false
  );
  assert.equal(
    validateMentionEvent("userA", "evt1", {
      userId: "userA",
      sessionId: "s1",
      matchedKeyword: "Awais",
      confidenceScore: 90,
      status: "ALERTING",
      isDeleted: true,
    }).valid,
    false
  );
  assert.equal(
    validateMentionEvent("userA", "evt1", {
      userId: "userA",
      sessionId: "s1",
      matchedKeyword: "Awais",
      confidenceScore: 90,
      status: "BOGUS",
    }).valid,
    false
  );
  assert.equal(
    validateMentionEvent("userA", "evt1", {
      userId: "userA",
      sessionId: "s1",
      matchedKeyword: "Awais",
      confidenceScore: 150,
      status: "ALERTING",
    }).valid,
    false
  );
});

test("evaluateUpdateNotification triggers only on eligible status transitions", () => {
  assert.equal(
    evaluateUpdateNotification(
      { status: "ALERTING", matchedKeyword: "Awais" },
      { status: "ALERTING", matchedKeyword: "Awais Updated" }
    ),
    null
  );
  assert.equal(
    evaluateUpdateNotification(
      { status: "SNOOZED" },
      { status: "ALERTING" }
    ),
    "MENTION_ALERT"
  );
  assert.equal(
    evaluateUpdateNotification(
      { status: "ALERTING" },
      { status: "ACKNOWLEDGED" }
    ),
    "STATUS_UPDATE"
  );
  assert.equal(
    evaluateUpdateNotification(
      { status: "ALERTING" },
      { status: "RESOLVED", isDeleted: true }
    ),
    null
  );
});

test("buildDeliveryId produces deterministic deduplication keys per revision, kind, and device", () => {
  const k1 = buildDeliveryId("evt1", 1, "MENTION_ALERT", "android_TECNO_LD7");
  const k2 = buildDeliveryId("evt1", 1, "MENTION_ALERT", "android_TECNO_LD7");
  const k3 = buildDeliveryId("evt1", 2, "STATUS_UPDATE", "android_TECNO_LD7");
  assert.equal(k1, k2);
  assert.notEqual(k1, k3);
});
