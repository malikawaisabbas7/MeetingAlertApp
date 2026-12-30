# Staging Deployment Plan — Meeting Alert

> **Status:** Pre-deployment plan only. **No Firebase project has been created, and no Cloud Functions, rules, or indexes have been deployed.**

---

## 1. Current Firebase Configuration Audit

- **Projects Found (`firebase projects:list`):** 7 projects exist on the account, including `meetingalertapp` (`433918660716`, `Resource Location ID: [Not specified]`). **No dedicated staging project exists yet.**
- **Existing Project Role:** Do **not** assume `meetingalertapp` is production until confirmed; do not create a `"production"` alias in `.firebaserc` until its role is verified.
- **`firebase.json`:** Configured for `firestore.rules`, `firestore.indexes.json`, `functions` (`source: "functions"`, `codebase: "default"`, `runtime: "nodejs22"`), and Emulators (`auth:9099`, `firestore:8080`, `functions:5001`, `ui:4000`).
- **`functions/package.json`:** Configured with `"engines": { "node": "22" }` (Node.js 22 LTS), `firebase-admin ^13.2.0`, `firebase-functions ^6.3.2`, `typescript ^5.7.3`.

---

## 2. Project Isolation, Explicit Targets & Android Flavors

1. **Create a dedicated staging project** in Firebase Console (only when approved):
   - Suggested Project ID: `meetingalertapp-staging`.
   - Always pass explicit `--project meetingalertapp-staging` in CLI deployment commands and run `firebase use` to verify the active project before every deployment.
2. **Android Gradle Product Flavors (`app/build.gradle.kts`):**
   - `prod` flavor: `com.meetingalert.app` → `app/src/prod/google-services.json`
   - `staging` flavor: `com.meetingalert.app.staging` (`applicationIdSuffix = ".staging"`) → `app/src/staging/google-services.json` (must come from the real staging Firebase Android app after project creation; never fabricated).
   - Allows both `stagingDebug` and `prodDebug` to be installed side-by-side on `TECNO_LD7` with zero risk of staging hitting `meetingalertapp`.
3. **Never commit secrets:** Keep `.env`, service-account JSON keys, and release keystores out of Git.

---

## 3. Blaze Billing & Expected Staging Costs

- **Requirement:** Cloud Functions v2 (`onMentionEventCreated`, `onMentionEventUpdated`, `recoverPendingDeliveries`, `deleteUserAccountData`) and Cloud Build require **Blaze** on `meetingalertapp-staging`.
- **Cloud Scheduler Free Tier:** Google Cloud provides 3 free Cloud Scheduler jobs per **billing account** (shared across all projects on that billing account, not 3 per project). Verify whether the other 6 Firebase projects already consume that allowance.
- **Safety Guard:** Set a **\$5/month Budget Alert** in Google Cloud Billing. Note: budget alerts notify at thresholds only—they do **not** cap or stop services automatically.

---

## 4. Firebase Region Selection (Non-Identical Service Regions)

- **Firestore Database Location (Immutable):** Once Firestore is provisioned in a region (e.g., `asia-south1`), its location **cannot be changed**.
- **Cloud Functions v2 Region:** Firestore-triggered functions should be placed in the same or closest supported Functions region to the Firestore database. Not every Firestore location has a 1:1 identical Functions region name (e.g., Google's location mapping places Functions in `asia-east2` for a Firestore database in `asia-south1`).
- **2nd-Gen Scheduled Functions:** `recoverPendingDeliveries` (`onSchedule("every 5 minutes")`) uses its own supported Cloud Functions / Cloud Scheduler region configuration. Verify supported region mappings in Firebase documentation before provisioning.

---

## 5. Firestore Indexes & Recovery Fairness

- **`firestore.indexes.json`:**
  - `fieldOverrides`: Enables `COLLECTION` `ASCENDING` and `COLLECTION_GROUP` `ASCENDING` on `deliveries.status` (used by `PENDING` collection-group recovery and any collection-scoped queries).
  - `indexes`: Adds two `COLLECTION_GROUP` composite indexes on `deliveries`:
    1. `(status ASC, nextRetryAtMs ASC)` — used by `FAILED` overdue recovery (`where("status", "==", "FAILED").where("nextRetryAtMs", "<=", now).orderBy("nextRetryAtMs", "asc")`).
    2. `(status ASC, leaseExpiresAtMs ASC)` — used by `SENDING` expired-lease recovery (`where("status", "==", "SENDING").where("leaseExpiresAtMs", "<=", now).orderBy("leaseExpiresAtMs", "asc")`).
- **Recovery Fairness (`recoverStuckDeliveries`):**
  - Queries only eligible overdue `FAILED` and expired `SENDING` records directly via the composite indexes above (plus `PENDING`), with cursor pagination (`startAfter(lastDoc)`, `pageSize = 50`, `maxPagesPerStatus = 10`).
  - Unready records (future `nextRetryAtMs` or active `SENDING` leases) are skipped at the index level and cannot starve overdue deliveries, even with >500 unready records.
  - `PERMANENT_FAILURE` records are excluded and never retried; concurrent claims remain atomic via `db.runTransaction`.

---

## 6. Mandatory Staging Verification Checklist (Before Any Production Decision)

1. **Auth & Sync:** Register two disposable staging test accounts (`testA@...`, `testB@...`) on `meetingalertapp-staging`.
2. **Two-Device FCM & Real Terminated Deep Link:**
   - Device A & Device B signed into `testA`.
   - Trigger `onMentionEventCreated` → tap real notification on Device B while app is **terminated**.
   - Acknowledge on Device B → verify `onMentionEventUpdated` sends `STATUS_UPDATE` to Device A.
3. **Scheduled Recovery:** Force a `FAILED` / expired `SENDING` doc and verify `recoverPendingDeliveries` recovers it within 5 minutes.
4. **Account Deletion Lost-Response Edge Case:**
   - Test `deleteUserAccountData` with a disposable account where server deletes Firestore + Auth user, client drops connection before receiving the response, and client retries `deleteAccount()`. Verify actual Firebase Auth SDK behavior on Android (do not treat arbitrary `UNAUTHENTICATED` errors as proof of successful deletion).
5. **Cross-User Isolation:** Verify `testB` cannot receive `testA` notifications or read `testA` data.

---

## 7. Rollback & Recovery Procedure

- **Firestore Rules / Indexes Rollback:**
  - `git checkout <known-good-commit> -- firestore.rules firestore.indexes.json && firebase deploy --only firestore:rules,firestore:indexes --project meetingalertapp-staging`
  - Or revert via Firebase Console → Firestore → Rules → Version History.
- **Cloud Functions Rollback (Source + Trigger Integrity):**
  - Roll back by checking out the known-good Git commit and redeploying (`firebase deploy --only functions --project meetingalertapp-staging`), rather than only switching a Cloud Run revision (which does not restore Firebase-managed Eventarc/Firestore trigger definitions).
- **Immediate Scheduled Job Pause:**
  - Pause `recoverPendingDeliveries` in Google Cloud Console → Cloud Scheduler.
