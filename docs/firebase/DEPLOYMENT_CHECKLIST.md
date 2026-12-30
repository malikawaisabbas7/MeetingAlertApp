# Deployment Checklist — Meeting Alert

> See [STAGING_DEPLOYMENT_PLAN.md](./STAGING_DEPLOYMENT_PLAN.md) for the complete pre-deployment plan, region guidance, and verification checklist.

1. **Create Dedicated Staging Project:** Create `meetingalertapp-staging` in Firebase Console (never test staging against `meetingalertapp`, and verify `firebase use` before every command).
2. **Firebase Plan & Scheduler Check:** Enable **Blaze** on `meetingalertapp-staging` and check Cloud Scheduler usage across the billing account (3 free jobs shared per billing account).
3. **Authentication & Android Staging App:** Enable **Email/Password** provider, register Android app `com.meetingalert.app.staging` with SHA-1/SHA-256 fingerprints, and place its `google-services.json` at `app/src/staging/google-services.json`.
4. **Build & Test Gate:**
   - `.\gradlew.bat testProdDebugUnitTest lintProdDebug assembleProdDebug --no-daemon --console=plain`
   - `npm --prefix functions ci && npm --prefix functions run build`
   - `firebase emulators:exec --only firestore "npm --prefix functions test"`
5. **Deploy Indexes First, Then Rules & Functions (Explicit `--project`, Only After Approval):**
   - `firebase deploy --only firestore:indexes --project meetingalertapp-staging`
   - `firebase deploy --only firestore:rules,functions --project meetingalertapp-staging`
6. **Rollback:** Restore the known-good Git commit and redeploy (`firebase deploy --only firestore:rules,functions --project meetingalertapp-staging`) so both source code and Firebase-managed triggers are restored cleanly.
7. **Secrets:** Never commit `google-services.json`, service-account keys, `.env`, or release keystores.
