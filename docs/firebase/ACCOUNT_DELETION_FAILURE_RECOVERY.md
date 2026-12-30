# Account Deletion Failure Recovery — Meeting Alert

## 1. Failure Scenarios & Handling
| Scenario | Handling | Status |
|---|---|---|
| **1. Firestore deletion succeeds, Auth deletion fails** | User remains signed in; client preserves local Room data and shows retryable error. Retry re-runs idempotent `recursiveDelete` and completes `auth.deleteUser(uid)`. | Implemented |
| **2. Client loses connection after server deletion succeeds** | Next retry or `FirebaseAuthInvalidUserException` (`ERROR_USER_NOT_FOUND`) is treated as completed server deletion: client signs out locally and purges Room data. | Implemented + Unit Tested |
| **3. Client retries already-completed deletion** | `deleteUserAccountData` catches `auth/user-not-found` and returns `{ success: true }`. | Implemented |
| **4. Auth session expires / 5. Recent login required** | `FirebaseAuthRecentLoginRequiredException` and `FirebaseFunctionsException.Code.UNAUTHENTICATED` trigger password re-authentication dialog in `SettingsScreen`. | Implemented |
| **6. Unexpected callable error** | Local Room data is preserved; error banner surfaced to user. | Implemented + Unit Tested |

- **Not Tested / Requires Staging Deployment:** Live `deleteUserAccountData` execution against a staging Firebase project with a dedicated test account.
