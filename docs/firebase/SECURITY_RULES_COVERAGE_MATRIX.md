# Firestore Security Rules Coverage Matrix — Meeting Alert

> **Suite:** `functions/test/firestore.rules.test.ts` — **5/5 tests passed** against live Firebase Firestore Emulator (`firebase emulators:exec --only firestore`).

| Rule / Boundary | Assertion Verified | Status |
|---|---|---|
| **Unauthenticated access** | `getDoc(users/userA)` as unauthenticated client fails (`PERMISSION_DENIED`). | Emulator Test Passed |
| **Cross-user profile & event read/update** | User B cannot read `users/userA`, read `mentionEvents/evt1`, or update `mentionEvents/evt1`. | Emulator Test Passed |
| **Cross-user device & event creation** | User B cannot read `users/userA/devices/d1` or create `users/userA/mentionEvents/evtX`. | Emulator Test Passed |
| **Immutable `userId`** | User A cannot reassign `userId` to `userB` on `mentionEvents` or `meetingProfiles` updates. | Emulator Test Passed |
| **Invalid `status` & `confidenceScore`** | Invalid `status` rejected on create/update; `confidenceScore = 105` rejected on create. | Emulator Test Passed |
| **Client deletion of `users/{uid}`** | `deleteDoc(users/userA)` rejected (`allow delete: if false`). | Emulator Test Passed |
| **Client writes to `deliveries`** | `setDoc(users/userA/mentionEvents/evt1/deliveries/d1)` rejected (`allow write: if false`). | Emulator Test Passed |
| **Valid owner operations** | User A create/read/update on own profile, `devices`, `meetingProfiles`, and valid `mentionEvents` succeed. | Emulator Test Passed |
