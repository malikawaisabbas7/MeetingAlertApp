# Account Deletion Workflow — Meeting Alert

## 1. Ordered Execution Flow
1. **Explicit Confirmation:** `SettingsScreen` displays `ConfirmActionDialog` before starting deletion.
2. **Session Stop:** `SessionLifecycleCoordinator` stops `FirestoreInboundSyncManager`, cancels `SyncWorker`, and clears the current device's FCM token while still authenticated.
3. **Trusted Cloud Cleanup:** `AuthRepositoryImpl` invokes the `deleteUserAccountData` HTTPS callable Cloud Function (which uses `request.auth.uid` strictly—never a client-passed UID—to recursively delete `users/{uid}` subcollections and delete the Firebase Auth user via Admin SDK).
4. **Re-authentication Guard:** If Firebase requires recent login (`FirebaseAuthRecentLoginRequiredException` or `UNAUTHENTICATED`), `SettingsScreen` prompts for password re-authentication (`reauthenticateAndDeleteAccount`).
5. **Local Purge Only After Cloud Confirmation:** Local Room tables (`pending_sync`, `mention_events`, `meeting_sessions`, `meeting_profiles`, `alert_settings`, `devices`, `user_profiles`) and DataStore session are cleared **only** after `deleteUserAccountData` returns success. If cloud deletion fails, local data is preserved so the user can retry without an ambiguous half-deleted state.

