# Physical Device Test Report — `TECNO_LD7` (`06128250C9000699`)

- **Physical-Device Test Passed:**
  1. ADB connected (`06128250C9000699`), Stage 6.1 `app-debug.apk` installed (`Performing Streamed Install Success`).
  2. App launched cleanly to Dashboard (`Good afternoon, Awais`, `Notifications ready`).
  3. Activated profile (`hhbb`), opened Dev Event Simulator, triggered `1. User's Name Mentioned` (`"I think Awais worked on that module."`).
  4. Verified live notification posted on `meeting_alert_critical` channel with `Acknowledge`, `Snooze 2m`, `Dismiss` actions.
  5. Verified tapping the live notification in the shade opened `Alert Center` and the `Alert Details` bottom sheet.
  6. Verified terminated cold-start launch (`am force-stop` + `am start --es extra_event_id ...`) restored session and opened `Alert Center` without crashing.
- **Not Tested / Requires Staging Deployment:** Live Firebase email registration/login and two-device FCM push on `TECNO_LD7`.
