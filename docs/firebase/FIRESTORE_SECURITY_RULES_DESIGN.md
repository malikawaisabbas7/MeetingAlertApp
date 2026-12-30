# Firestore Security Rules Design — Meeting Alert

> **Current State:** `firestore.rules` already enforces `isOwner(userId)` across `users/{userId}` and subcollections, plus `confidenceScore` `0..100` on `mentionEvents` create.  
> **Goal:** Harden rules for production multi-device sync, field validation, and Cloud-Function-only audit logs.

---

## 1. Security Principles

1. **Strict Tenant Isolation:** Every document lives under `users/{userId}/...`. No cross-user reads or writes are permitted (`request.auth != null && request.auth.uid == userId`).
2. **User ID Immutability:** On `update`, `request.resource.data.userId == resource.data.userId` (prevents reassigning ownership).
3. **Trusted Server-Only Paths:** `deliveries/{deliveryId}` should be **read-only** for the owning user and **write-forbidden** for clients (`allow write: if false;`), since only Cloud Functions (Admin SDK, bypassing rules) write FCM delivery logs.
4. **Schema & Bounds Validation:**
   - `mentionEvents`: `confidenceScore is int && confidenceScore >= 0 && confidenceScore <= 100`, `matchedKeyword is string && matchedKeyword.size() > 0 && matchedKeyword.size() <= 200`, `status in ['DETECTED','ALERTING','ACKNOWLEDGED','SNOOZED','RESOLVED','DISMISSED','EXPIRED']`.
   - `meetingProfiles`: `name is string && name.size() > 0 && name.size() <= 100`.
   - `keywords`: `value is string && value.size() > 0 && value.size() <= 120`.
   - `alertSettings`: `repeatIntervalSeconds >= 10 && repeatIntervalSeconds <= 3600`, `maxRepetitions >= 0 && maxRepetitions <= 20`, `dataRetentionDays >= 1 && dataRetentionDays <= 365`.
5. **Server Timestamp Enforcement (Recommended):** Ensure `serverUpdatedAt == request.time` on client writes where server timestamps are used for ordering.

---

## 2. Proposed Production `firestore.rules` Blueprint

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    function isSignedIn() {
      return request.auth != null;
    }

    function isOwner(userId) {
      return isSignedIn() && request.auth.uid == userId;
    }

    function validString(val, minLen, maxLen) {
      return val is string && val.size() >= minLen && val.size() <= maxLen;
    }

    match /users/{userId} {
      allow read: if isOwner(userId);
      allow create, update: if isOwner(userId)
        && (!('userId' in request.resource.data) || request.resource.data.userId == userId);
      allow delete: if isOwner(userId);

      match /meetingProfiles/{profileId} {
        allow read: if isOwner(userId);
        allow create, update: if isOwner(userId)
          && request.resource.data.userId == userId
          && validString(request.resource.data.name, 1, 100);
        allow delete: if isOwner(userId);

        match /keywords/{keywordId} {
          allow read: if isOwner(userId);
          allow create, update: if isOwner(userId)
            && request.resource.data.profileId == profileId
            && validString(request.resource.data.value, 1, 120);
          allow delete: if isOwner(userId);
        }
      }

      match /devices/{deviceId} {
        allow read, create, update, delete: if isOwner(userId)
          && (request.method == 'delete' || request.resource.data.userId == userId);
      }

      match /alertSettings/{settingId} {
        allow read: if isOwner(userId);
        allow create, update: if isOwner(userId)
          && settingId == 'default'
          && request.resource.data.userId == userId
          && request.resource.data.repeatIntervalSeconds >= 10
          && request.resource.data.maxRepetitions >= 0
          && request.resource.data.dataRetentionDays >= 1;
        allow delete: if isOwner(userId);
      }

      match /meetingSessions/{sessionId} {
        allow read: if isOwner(userId);
        allow create, update: if isOwner(userId)
          && request.resource.data.userId == userId;
        allow delete: if isOwner(userId);
      }

      match /mentionEvents/{eventId} {
        allow read: if isOwner(userId);
        allow create: if isOwner(userId)
          && request.resource.data.userId == userId
          && request.resource.data.confidenceScore is int
          && request.resource.data.confidenceScore >= 0
          && request.resource.data.confidenceScore <= 100
          && validString(request.resource.data.matchedKeyword, 1, 200);
        allow update: if isOwner(userId)
          && request.resource.data.userId == userId
          && request.resource.data.confidenceScore is int
          && request.resource.data.confidenceScore >= 0
          && request.resource.data.confidenceScore <= 100;
        allow delete: if isOwner(userId);

        // Server-written FCM delivery audit logs: clients may read, never write
        match /deliveries/{deliveryId} {
          allow read: if isOwner(userId);
          allow write: if false;
        }
      }
    }
  }
}
```

---

## 3. Operations Reserved for Trusted Cloud Functions

- **Cross-device FCM fan-out** (`onMentionEventCreated`, `onMentionEventUpdated`) — clients must never hold FCM server keys or push directly to other devices.
- **Invalid FCM token pruning** — Cloud Functions clean up unregistered tokens reported by the FCM Admin SDK.
- **Recursive account deletion** (`deleteUserAccountData`) — client SDKs cannot atomically delete nested subcollections (`meetingProfiles/{id}/keywords/*`, `mentionEvents/{id}/deliveries/*`) without leaving orphaned documents if the app closes mid-loop.
