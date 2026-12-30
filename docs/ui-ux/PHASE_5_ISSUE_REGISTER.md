# Phase 5 Stage A — UI/UX Issue Register

| ID | Severity | Status (Verified in Code) | Description | Planned Stage |
|---|---|---|---|---|
| **DASH-02** | P3 (Low) | **FIXED (Code + Lint/Build PASS)** | Replaced `Icons.Outlined.Tag` → `Icons.Outlined.NotificationsActive` and `Icons.Outlined.History` → `Icons.Outlined.Alarm` in `DashboardScreen.kt`. Pending user visual check on `TECNO LD7`. | Stage C (Dashboard) |
| **SET-02** | P3 (Low) | **CLOSED (Verified on `TECNO LD7`)** | Replaced empty `Connected Devices` card with honest empty state and structured device rows (`This device` pill, push readiness) — verified in `e_settings_main.png`. | Stage E (Settings) |
| **NSET-01** | P3 (Low) | **CLOSED (Verified on `TECNO LD7`)** | Sliders hold local draft float state during drag and persist only in `onValueChangeFinished`; `30s → 62s` persisted across screen reopen (`e_nset01_persisted.png`). | Stage E (Notification Settings) |
| **UI-01** | P3 (Low) | **CLOSED (Verified on `TECNO LD7`)** | Removed ALL-CAPS `LIGHT`/`DARK`/`SYSTEM` chips and stacked full-width `OutlinedButton`s in Settings; using `SettingsGroupCard` + `SettingsRow` (`e_settings_main.png`, `e_settings_bottom.png`). | Stage B & E |
| **THEME-01** | P2 (Product Req) | **CLOSED (Verified on `TECNO LD7`)** | Permanent dark lock + `#0B0B10` cold-start window + `values-v27` nav bar + Settings theme selector removed (`theme_mode` DataStore key preserved). | Stage B / Stage E |
| **NAV-UX-01** | P3 (Low) | **CLOSED (Verified on `TECNO LD7`)** | Removed redundant root-tab back arrows on `Profiles`, `Alerts`, `History`, and `Settings`. | Stage D & E |
| **UI-RAD-01** | P3 (Low) | **CLOSED (Stage B–F Code PASS; Simulator verified on `TECNO LD7`)** | Unified `16.dp`/`14.dp`/`12.dp` radii and `MeetingAlertSpacing` across Auth, Onboarding, Simulator, and all Stage B–E screens. | Stage B–F |
| **SIM-UI-01** | P4 (Polish) | **CLOSED (Verified on `TECNO LD7`)** | Replaced `StatusDotPill` on scenario cards with wrapping `SimulatorExpectedPill`; Scenario 6 `"Deduped if triggered within 15s"` wraps cleanly with zero clipping (`f_simulator_scenarios_fixed.png`, `f_simulator_bottom_fixed.png`). | Stage F Polish |
| **HIST-CNT-01** | P2 (Data Consistency) | **CLOSED (Verified on `TECNO LD7`)** | Atomic `@Transaction` + SQLite `COUNT(*)` recomputation, `insertIfAbsent` dedupe, `upsertPreservingCounts`, `buildSessionPayload` with `syncRevision`, `SimulatorScreen` reuse fix. **67/67 unit tests, 0 lint errors, and `6/6` real SQLite Room instrumentation tests (`OK (6 tests)` in `1.008s`) passed on `TECNO LD7`.** | Stage H |
| **PROF-FAB-01** | P4 (Polish) | **OPEN (Observed Stage G)** | In `g_reg_profiles.png`, `+` FAB slightly overlaps the Delete icon on the 2nd profile card before scrolling. | Optional polish |
