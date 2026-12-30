export const VALID_ALERT_STATUSES = [
  "DETECTED",
  "ALERTING",
  "ACKNOWLEDGED",
  "SNOOZED",
  "RESOLVED",
  "DISMISSED",
  "EXPIRED",
] as const;

export type AlertStatus = (typeof VALID_ALERT_STATUSES)[number];

export interface MentionEventData {
  eventId?: unknown;
  userId?: unknown;
  sessionId?: unknown;
  profileId?: unknown;
  platform?: unknown;
  matchedKeyword?: unknown;
  category?: unknown;
  priority?: unknown;
  confidenceScore?: unknown;
  status?: unknown;
  source?: unknown;
  syncRevision?: unknown;
  isDeleted?: unknown;
  detectedAtEpochMs?: unknown;
}

export interface ValidatedMentionEvent {
  eventId: string;
  userId: string;
  sessionId: string;
  profileId: string;
  platform: string;
  matchedKeyword: string;
  category: string;
  priority: string;
  confidenceScore: number;
  status: AlertStatus;
  source: string;
  syncRevision: number;
  detectedAtEpochMs: number;
}

export function isValidAlertStatus(value: unknown): value is AlertStatus {
  return typeof value === "string" && (VALID_ALERT_STATUSES as readonly string[]).includes(value);
}

export function validateMentionEvent(
  paramUserId: string,
  paramEventId: string,
  data: MentionEventData | undefined
): { valid: true; event: ValidatedMentionEvent } | { valid: false; reason: string } {
  if (!data) return { valid: false, reason: "Missing document data" };
  if (data.isDeleted === true) return { valid: false, reason: "Event is soft-deleted" };
  if (data.userId !== paramUserId) return { valid: false, reason: "Owner UID mismatch" };
  if (typeof data.sessionId !== "string" || !data.sessionId.trim()) {
    return { valid: false, reason: "Missing sessionId" };
  }
  if (typeof data.matchedKeyword !== "string" || !data.matchedKeyword.trim()) {
    return { valid: false, reason: "Missing matchedKeyword" };
  }
  if (!isValidAlertStatus(data.status)) {
    return { valid: false, reason: `Unsupported status: ${String(data.status)}` };
  }
  const confidence = typeof data.confidenceScore === "number" ? data.confidenceScore : -1;
  if (!Number.isInteger(confidence) || confidence < 0 || confidence > 100) {
    return { valid: false, reason: `Invalid confidenceScore: ${String(data.confidenceScore)}` };
  }

  return {
    valid: true,
    event: {
      eventId: typeof data.eventId === "string" && data.eventId ? data.eventId : paramEventId,
      userId: paramUserId,
      sessionId: data.sessionId,
      profileId: typeof data.profileId === "string" && data.profileId ? data.profileId : "default",
      platform: typeof data.platform === "string" && data.platform ? data.platform : "GOOGLE_MEET",
      matchedKeyword: data.matchedKeyword,
      category: typeof data.category === "string" && data.category ? data.category : "GENERAL_MENTION",
      priority: typeof data.priority === "string" && data.priority ? data.priority : "MEDIUM",
      confidenceScore: confidence,
      status: data.status,
      source: typeof data.source === "string" && data.source ? data.source : "CHROME_EXTENSION",
      syncRevision: typeof data.syncRevision === "number" ? data.syncRevision : 0,
      detectedAtEpochMs: typeof data.detectedAtEpochMs === "number" ? data.detectedAtEpochMs : Date.now(),
    },
  };
}

export type NotificationKind = "MENTION_ALERT" | "STATUS_UPDATE";

/**
 * Deterministic notification eligibility policy for mention event updates.
 * - Deletion-only updates never notify.
 * - Transition into DETECTED/ALERTING (e.g., SNOOZED -> ALERTING) sends MENTION_ALERT.
 * - Transition into ACKNOWLEDGED/RESOLVED/DISMISSED/EXPIRED sends STATUS_UPDATE to stop other devices' alarms.
 * - Unrelated field edits with unchanged status never notify.
 */
export function evaluateUpdateNotification(
  before: MentionEventData | undefined,
  after: MentionEventData | undefined
): NotificationKind | null {
  if (!before || !after) return null;
  if (after.isDeleted === true) return null;
  if (!isValidAlertStatus(after.status)) return null;
  if (before.status === after.status) return null;

  if (after.status === "ALERTING" || after.status === "DETECTED") {
    return "MENTION_ALERT";
  }
  if (
    after.status === "ACKNOWLEDGED" ||
    after.status === "RESOLVED" ||
    after.status === "DISMISSED" ||
    after.status === "EXPIRED"
  ) {
    return "STATUS_UPDATE";
  }
  return null;
}

/**
 * Stable, atomic deduplication key per (eventId, syncRevision, notificationKind, deviceId).
 * Prevents duplicate notifications on Cloud Function retries while allowing legitimate
 * later revisions (e.g., SNOOZED -> ALERTING or STATUS_UPDATE) to deliver cleanly.
 */
export function buildDeliveryId(
  eventId: string,
  syncRevision: number,
  kind: NotificationKind,
  deviceId: string
): string {
  const safeDevice = deviceId.replace(/[^a-zA-Z0-9_-]/g, "_");
  return `${eventId}_r${syncRevision}_${kind}_${safeDevice}`;
}
