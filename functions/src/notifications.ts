import * as admin from "firebase-admin";
import { buildDeliveryId, NotificationKind, ValidatedMentionEvent } from "./validation";

export interface DeviceRecord {
  deviceId: string;
  deviceType: string;
  fcmToken: string;
}

export type DeliveryState =
  | "PENDING"
  | "SENDING"
  | "SENT"
  | "FAILED"
  | "INVALID_TOKEN"
  | "PERMANENT_FAILURE";

export const DELIVERY_LEASE_MS = 60_000;
export const MAX_DELIVERY_ATTEMPTS = 5;

const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

export interface MessagingAdapter {
  send(message: admin.messaging.TokenMessage): Promise<string>;
}

export function buildFcmPayload(
  event: ValidatedMentionEvent,
  kind: NotificationKind
): Record<string, string> {
  return kind === "STATUS_UPDATE"
    ? {
        type: "STATUS_UPDATE",
        eventId: event.eventId,
        userId: event.userId,
        status: event.status,
        syncRevision: String(event.syncRevision),
      }
    : {
        type: "MENTION_ALERT",
        schemaVersion: "1",
        eventId: event.eventId,
        userId: event.userId,
        sessionId: event.sessionId,
        profileId: event.profileId,
        platform: event.platform,
        matchedKeyword: event.matchedKeyword,
        category: event.category,
        priority: event.priority,
        confidenceScore: String(event.confidenceScore),
        detectedAtEpochMs: String(event.detectedAtEpochMs),
        syncRevision: String(event.syncRevision),
      };
}

export async function dispatchEventNotifications(
  db: admin.firestore.Firestore,
  messaging: MessagingAdapter,
  event: ValidatedMentionEvent,
  kind: NotificationKind,
  nowMs: () => number = () => Date.now(),
  throwOnTransientFailure: boolean = false
): Promise<{ sent: number; skippedDuplicates: number; failed: number }> {
  if (kind === "MENTION_ALERT" && event.source === "ANDROID_SIMULATOR") {
    return { sent: 0, skippedDuplicates: 0, failed: 0 };
  }
  if (kind === "MENTION_ALERT" && event.status !== "DETECTED" && event.status !== "ALERTING") {
    return { sent: 0, skippedDuplicates: 0, failed: 0 };
  }

  const devicesSnap = await db
    .collection("users")
    .doc(event.userId)
    .collection("devices")
    .where("deviceType", "==", "ANDROID")
    .get();

  const recipients: DeviceRecord[] = [];
  for (const doc of devicesSnap.docs) {
    const data = doc.data();
    if (data.isDeleted === true || data.isActiveSession === false) continue;
    const token = data.fcmToken;
    if (typeof token === "string" && token.trim().length > 0) {
      recipients.push({
        deviceId: doc.id,
        deviceType: String(data.deviceType ?? "ANDROID"),
        fcmToken: token,
      });
    }
  }

  if (recipients.length === 0) {
    return { sent: 0, skippedDuplicates: 0, failed: 0 };
  }

  let sent = 0;
  let skippedDuplicates = 0;
  let transientFailures = 0;
  const payload = buildFcmPayload(event, kind);

  for (const recipient of recipients) {
    const deliveryId = buildDeliveryId(event.eventId, event.syncRevision, kind, recipient.deviceId);
    const deliveryRef = db
      .collection("users")
      .doc(event.userId)
      .collection("mentionEvents")
      .doc(event.eventId)
      .collection("deliveries")
      .doc(deliveryId);

    const outcome = await attemptDeliveryWithClaim(
      db,
      messaging,
      deliveryRef,
      event.userId,
      recipient.deviceId,
      recipient.fcmToken,
      kind,
      event.syncRevision,
      payload,
      nowMs
    );

    if (outcome === "SENT") sent++;
    else if (outcome === "SKIPPED") skippedDuplicates++;
    else if (outcome === "FAILED") transientFailures++;
  }

  if (throwOnTransientFailure && transientFailures > 0) {
    throw new Error(`Transient FCM delivery failure for ${transientFailures} device(s) on event ${event.eventId}`);
  }

  return { sent, skippedDuplicates, failed: transientFailures };
}

/**
 * Scheduled recovery sweep for PENDING, overdue FAILED (nextRetryAtMs <= now),
 * and expired SENDING leases (leaseExpiresAtMs <= now).
 *
 * Uses direct timestamp-filtered queries ordered ascending so unready records
 * (future nextRetryAtMs or active SENDING leases) are skipped at the Firestore index level
 * and cannot starve overdue deliveries regardless of backlog size.
 */
export async function recoverStuckDeliveries(
  db: admin.firestore.Firestore,
  messaging: MessagingAdapter,
  nowMs: () => number = () => Date.now(),
  pageSize: number = 50,
  maxPagesPerStatus: number = 10
): Promise<{ recovered: number; skipped: number; failed: number }> {
  const now = nowMs();

  let recovered = 0;
  let skipped = 0;
  let failed = 0;

  const buildEligibleQuery = (status: DeliveryState): admin.firestore.Query => {
    const base = db.collectionGroup("deliveries").where("status", "==", status);
    return whenStatusQuery(base, status, now);
  };

  for (const targetStatus of ["PENDING", "FAILED", "SENDING"] as DeliveryState[]) {
    let lastDoc: admin.firestore.QueryDocumentSnapshot | null = null;
    for (let page = 0; page < maxPagesPerStatus; page++) {
      let query = buildEligibleQuery(targetStatus).limit(pageSize);
      if (lastDoc) {
        query = query.startAfter(lastDoc);
      }

      const snap = await query.get();
      if (snap.empty) break;

      for (const doc of snap.docs) {
        const data = doc.data();
        const status = data.status as DeliveryState | undefined;
        const userId = typeof data.userId === "string" ? data.userId : "";
        const deviceId = typeof data.deviceId === "string" ? data.deviceId : "";
        const payload = data.payload as Record<string, string> | undefined;
        const kind = (data.notificationKind as NotificationKind | undefined) ?? "MENTION_ALERT";
        const syncRevision = typeof data.syncRevision === "number" ? data.syncRevision : 0;

        if (!userId || !deviceId || !payload) {
          skipped++;
          continue;
        }

        if (status === "SENDING") {
          const lease = typeof data.leaseExpiresAtMs === "number" ? data.leaseExpiresAtMs : 0;
          if (now < lease) {
            skipped++;
            continue;
          }
        }

        if (status === "FAILED") {
          const nextRetryAt = typeof data.nextRetryAtMs === "number" ? data.nextRetryAtMs : 0;
          if (now < nextRetryAt) {
            skipped++;
            continue;
          }
        }

        const deviceSnap = await db.collection("users").doc(userId).collection("devices").doc(deviceId).get();
        const deviceData = deviceSnap.data();
        const fcmToken = deviceData?.fcmToken;
        if (
          !deviceSnap.exists ||
          deviceData?.isDeleted === true ||
          deviceData?.isActiveSession === false ||
          typeof fcmToken !== "string" ||
          !fcmToken.trim()
        ) {
          await doc.ref.set(
            { status: "INVALID_TOKEN" as DeliveryState, leaseExpiresAtMs: null, errorCode: "NO_ACTIVE_TOKEN" },
            { merge: true }
          );
          skipped++;
          continue;
        }

        const outcome = await attemptDeliveryWithClaim(
          db,
          messaging,
          doc.ref,
          userId,
          deviceId,
          fcmToken,
          kind,
          syncRevision,
          payload,
          nowMs
        );

        if (outcome === "SENT") recovered++;
        else if (outcome === "SKIPPED") skipped++;
        else if (outcome === "FAILED") failed++;
      }

      if (snap.docs.length < pageSize) break;
      lastDoc = snap.docs[snap.docs.length - 1];
    }
  }

  return { recovered, skipped, failed };
}

function whenStatusQuery(
  base: admin.firestore.Query,
  status: DeliveryState,
  now: number
): admin.firestore.Query {
  if (status === "FAILED") {
    return base.where("nextRetryAtMs", "<=", now).orderBy("nextRetryAtMs", "asc");
  }
  if (status === "SENDING") {
    return base.where("leaseExpiresAtMs", "<=", now).orderBy("leaseExpiresAtMs", "asc");
  }
  return base;
}

async function attemptDeliveryWithClaim(
  db: admin.firestore.Firestore,
  messaging: MessagingAdapter,
  deliveryRef: admin.firestore.DocumentReference,
  userId: string,
  deviceId: string,
  fcmToken: string,
  kind: NotificationKind,
  syncRevision: number,
  payload: Record<string, string>,
  nowMs: () => number
): Promise<"SENT" | "SKIPPED" | "FAILED" | "INVALID_TOKEN"> {
  const now = nowMs();
  const leaseUntil = now + DELIVERY_LEASE_MS;

  const claimResult = await db.runTransaction(async (tx): Promise<{ proceed: boolean; attempt: number }> => {
    const existing = await tx.get(deliveryRef);
    if (!existing.exists) {
      tx.set(deliveryRef, {
        deliveryId: deliveryRef.id,
        userId,
        deviceId,
        notificationKind: kind,
        syncRevision,
        payload,
        status: "SENDING" as DeliveryState,
        attemptCount: 1,
        leaseExpiresAtMs: leaseUntil,
        createdAt: admin.firestore.FieldValue.serverTimestamp(),
      });
      return { proceed: true, attempt: 1 };
    }

    const data = existing.data() ?? {};
    const status = data.status as DeliveryState | undefined;
    const existingLease = typeof data.leaseExpiresAtMs === "number" ? data.leaseExpiresAtMs : 0;
    const prevAttempts = typeof data.attemptCount === "number" ? data.attemptCount : 0;

    if (status === "SENT" || status === "INVALID_TOKEN" || status === "PERMANENT_FAILURE") {
      return { proceed: false, attempt: prevAttempts };
    }
    if (status === "SENDING" && now < existingLease) {
      return { proceed: false, attempt: prevAttempts };
    }
    if (prevAttempts >= MAX_DELIVERY_ATTEMPTS) {
      tx.set(
        deliveryRef,
        { status: "PERMANENT_FAILURE" as DeliveryState, leaseExpiresAtMs: null },
        { merge: true }
      );
      return { proceed: false, attempt: prevAttempts };
    }

    const nextAttempt = prevAttempts + 1;
    tx.set(
      deliveryRef,
      {
        status: "SENDING" as DeliveryState,
        attemptCount: nextAttempt,
        leaseExpiresAtMs: leaseUntil,
        lastAttemptAtMs: now,
        payload,
      },
      { merge: true }
    );
    return { proceed: true, attempt: nextAttempt };
  });

  if (!claimResult.proceed) {
    return "SKIPPED";
  }

  try {
    await messaging.send({
      token: fcmToken,
      data: payload,
      android: {
        priority: "high",
        ttl: 120 * 1000,
      },
    });
    await deliveryRef.set(
      {
        status: "SENT" as DeliveryState,
        leaseExpiresAtMs: null,
        nextRetryAtMs: null,
        sentAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    return "SENT";
  } catch (err: unknown) {
    const errorCode =
      typeof err === "object" && err !== null && "code" in err
        ? String((err as { code: unknown }).code)
        : "UNKNOWN";

    if (INVALID_TOKEN_CODES.has(errorCode)) {
      await deliveryRef.set(
        {
          status: "INVALID_TOKEN" as DeliveryState,
          leaseExpiresAtMs: null,
          errorCode,
          failedAt: admin.firestore.FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
      await db
        .collection("users")
        .doc(userId)
        .collection("devices")
        .doc(deviceId)
        .set(
          {
            fcmToken: null,
            isActiveSession: false,
            tokenInvalidatedAt: admin.firestore.FieldValue.serverTimestamp(),
          },
          { merge: true }
        );
      return "INVALID_TOKEN";
    }

    const isPermanent = claimResult.attempt >= MAX_DELIVERY_ATTEMPTS;
    const backoffMs = Math.min(300_000, 15_000 * Math.pow(2, claimResult.attempt - 1));
    await deliveryRef.set(
      {
        status: (isPermanent ? "PERMANENT_FAILURE" : "FAILED") as DeliveryState,
        leaseExpiresAtMs: null,
        nextRetryAtMs: isPermanent ? null : nowMs() + backoffMs,
        errorCode,
        failedAt: admin.firestore.FieldValue.serverTimestamp(),
      },
      { merge: true }
    );
    return "FAILED";
  }
}
