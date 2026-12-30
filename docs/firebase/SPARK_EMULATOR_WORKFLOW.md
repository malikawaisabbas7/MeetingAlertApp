# Spark Plan & Local Firebase Emulator Workflow — Meeting Alert

> **Purpose:** Continue full Android + Auth + Firestore + Cloud Functions development locally while `meetingalertapp-staging` remains on the Firebase Spark plan.

---

## 1. Environment Modes

| Build / Flag | Target Firebase | Blaze Required? |
|---|---|---|
| `prodDebug` / `prodRelease` | **Always** live `meetingalertapp` (hard-locked: `USE_FIREBASE_EMULATOR = false`) | N/A |
| `stagingRelease` | **Always** live `meetingalertapp-staging` (never emulators, HTTPS-only) | For deployed Functions |
| `stagingDebug` (default, no flags) | Live `meetingalertapp-staging` (Auth + Firestore work on Spark; Functions not deployed) | No (Auth/Firestore) |
| `stagingDebug -PuseFirebaseEmulator=true` | Local Firebase Emulators (`9099`, `8080`, `5001`) | **No** |

---

## 2. Windows Commands — Starting & Stopping Emulators

1. **Build Cloud Functions & start Emulators (Terminal 1):**
   ```powershell
   cd "e:\ANDROID APPS by Awais Abbas\MeetingAlertApp Folder\MeetingAlertApp"
   npm --prefix functions run build
   firebase emulators:start --only auth,firestore,functions --project meetingalertapp-staging
   ```
   - Emulator UI: `http://127.0.0.1:4000`
   - **To stop:** Press `Ctrl + C` in Terminal 1.

2. **Run automated Cloud Functions + Security Rules Emulator suite (no Blaze needed):**
   ```powershell
   cd "e:\ANDROID APPS by Awais Abbas\MeetingAlertApp Folder\MeetingAlertApp"
   npm --prefix functions run build
   firebase emulators:exec --only auth,firestore,functions --project meetingalertapp-staging "npm --prefix functions test"
   ```

---

## 3. Connecting Android `stagingDebug` to Local Emulators

### Option A: Android Studio Emulator (`10.0.2.2` default)
```powershell
cd "e:\ANDROID APPS by Awais Abbas\MeetingAlertApp Folder\MeetingAlertApp"
.\gradlew.bat installStagingDebug "-PuseFirebaseEmulator=true" --no-daemon --console=plain
```

### Option B: Physical `TECNO_LD7` Over USB (`adb reverse` + `127.0.0.1`, No Firewall Ports Exposed)
```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb reverse tcp:9099 tcp:9099
& $adb reverse tcp:8080 tcp:8080
& $adb reverse tcp:5001 tcp:5001

cd "e:\ANDROID APPS by Awais Abbas\MeetingAlertApp Folder\MeetingAlertApp"
.\gradlew.bat installStagingDebug "-PuseFirebaseEmulator=true" "-PfirebaseEmulatorHost=127.0.0.1" --no-daemon --console=plain
```
*(Re-run the three `adb reverse` commands if you unplug/reconnect the USB cable.)*

### Switching Back to Live Spark `meetingalertapp-staging` (Auth + Firestore Only)
```powershell
.\gradlew.bat installStagingDebug --no-daemon --console=plain
```

---

## 4. What Can Be Tested Locally vs. What Requires Blaze

- **Works 100% Locally Without Blaze:**
  - Email/Password registration, login, logout, password reset (Auth Emulator & Spark Auth).
  - Real-time Firestore two-way sync, conflict resolution, tombstones, and `firestore.rules` enforcement.
  - `onMentionEventCreated` and `onMentionEventUpdated` triggers + `deleteUserAccountData` callable in Functions Emulator.
  - `recoverStuckDeliveries()` fairness, lease recovery, and 505+ record pagination tests.
- **Requires Future Blaze Deployment:**
  - Live `onMentionEventCreated` / `onMentionEventUpdated` / `deleteUserAccountData` hosted in Google Cloud.
  - Live Cloud Scheduler execution of `recoverPendingDeliveries` every 5 minutes.
  - Live multi-device FCM push delivery between two physical phones via Google FCM servers.
