import * as admin from "firebase-admin";
import { onDocumentCreated, onDocumentUpdated } from "firebase-functions/v2/firestore";
import { HttpsError, onCall } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { dispatchEventNotifications, recoverStuckDeliveries } from "./notifications";
import { evaluateUpdateNotification, validateMentionEvent } from "./validation";

if (admin.apps.length === 0) {
  admin.initializeApp();
}

const db = admin.firestore();
const messaging = admin.messaging();

export const onMentionEventCreated = onDocumentCreated(
  {
    document: "users/{userId}/mentionEvents/{eventId}",
    retry: true,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const validation = validateMentionEvent(
      event.params.userId,
      event.params.eventId,
      snap.data()
    );
    if (!validation.valid) {
      return;
    }

    await dispatchEventNotifications(db, messaging, validation.event, "MENTION_ALERT", () => Date.now(), true);
  }
);

export const onMentionEventUpdated = onDocumentUpdated(
  {
    document: "users/{userId}/mentionEvents/{eventId}",
    retry: true,
  },
  async (event) => {
    const beforeSnap = event.data?.before;
    const afterSnap = event.data?.after;
    if (!beforeSnap || !afterSnap) return;

    const notificationKind = evaluateUpdateNotification(beforeSnap.data(), afterSnap.data());
    if (!notificationKind) return;

    const validation = validateMentionEvent(
      event.params.userId,
      event.params.eventId,
      afterSnap.data()
    );
    if (!validation.valid) return;

    await dispatchEventNotifications(db, messaging, validation.event, notificationKind, () => Date.now(), true);
  }
);

export const recoverPendingDeliveries = onSchedule("every 5 minutes", async () => {
  await recoverStuckDeliveries(db, messaging);
});

export const deleteUserAccountData = onCall(async (request) => {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError("unauthenticated", "Authentication is required to delete account data.");
  }

  const uid = request.auth.uid;
  const userDocRef = db.collection("users").doc(uid);

  try {
    // Idempotent recursive delete of all user subcollections (profiles, keywords, devices, sessions, events, deliveries)
    await db.recursiveDelete(userDocRef);

    // Delete Firebase Auth user; treat auth/user-not-found as already-completed (idempotent retry)
    try {
      await admin.auth().deleteUser(uid);
    } catch (authErr: unknown) {
      const code =
        typeof authErr === "object" && authErr !== null && "code" in authErr
          ? String((authErr as { code: unknown }).code)
          : "";
      if (code !== "auth/user-not-found") {
        throw authErr;
      }
    }

    return { success: true, deletedUserId: uid };
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Failed to delete user account data.";
    throw new HttpsError("internal", message);
  }
});
