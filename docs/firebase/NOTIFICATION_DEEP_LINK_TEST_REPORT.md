# Notification Deep-Link Test Report — Meeting Alert

| Scenario | Status | Evidence |
|---|---|---|
| **1. App foreground/background (`onNewIntent`) + valid event** | **Physical-device test passed** | Tapped real `HIGH: "Awais" mentioned` notification in shade on `TECNO_LD7` → opened `Alert Center` + `Alert Details` sheet. |
| **2. App terminated (`onCreate`) + valid event** | **Physical-device test passed (Intent launch only)** | `am force-stop` + `am start --es extra_event_id ...` restored Local Dev session and opened `Alert Center` cleanly. Note: this tests cold-start intent handling, which is **not** identical to tapping a real notification while the app is terminated. |
| **3. Missing event (`extra_event_id`)** | **Physical-device test passed** | Tested in Stage 5 (`test_missing_evt`) — consumed gracefully with no crash. |
| **4. Wrong-user / signed-out / deleted event** | **Implemented + Code Inspected** | `MeetingAlertRoot` gates navigation on `state.isAuthenticated`; `AlertsScreen` queries only `currentUser.userId` with `isDeleted = 0`. |
| **5. Repeated notification taps** | **Implemented** | `launchSingleTop = true` prevents duplicate back-stack destinations. |
