# Firestore Security Rules Verification — Meeting Alert

---

## 1. Enforced Security Boundaries (`firestore.rules`)
- **Strict Tenant Isolation:** `isOwner(userId)` requires `request.auth != null && request.auth.uid == userId`.
- **Immutable Owner UID:** `ownerUnchanged(userId)` prevents reassigning `userId` on `update` for `meetingProfiles`, `devices`, `meetingSessions`, and `mentionEvents`.
- **Status & Confidence Validation:** `mentionEvents` enforces `confidenceScore` integer `0..100` and `status in ['DETECTED','ALERTING','ACKNOWLEDGED','SNOOZED','RESOLVED','DISMISSED','EXPIRED']` on both `create` and `update`.
- **Server-Only Paths:** `deliveries/{deliveryId}` forbids all client writes (`allow write: if false`).
- **Protected Account Deletion:** `users/{userId}` forbids direct client `delete` (`allow delete: if false`), reserving recursive deletion for `deleteUserAccountData` Cloud Function (Admin SDK).

## 2. Automated Verification (`functions/test/firestore.rules.test.ts`)
Uses `@firebase/rules-unit-testing` against the Firestore Emulator to verify:
1. User A can read/write own docs; User B cannot read or update User A's docs.
2. Owner `userId` cannot be changed on `update`.
3. Invalid `status` values are rejected on `create` and `update`.
4. Client `delete` on `users/{userId}` and client writes to `deliveries` are rejected.
