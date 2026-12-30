# Phase 5 Stage A — Design System & UI/UX Audit

> **Status:** Read-Only Audit Complete — **Zero Application Code Modified**  
> **Official Direction:** **Obsidian & Luminous Iris — Permanent Dark Theme Only**  
> **Baseline:** Phase 4 approved (56/56 unit, 14/14 emulator, 2/2 SQLite migration, 10/10 manual `TECNO LD7` walkthroughs)

---

## 1. Architecture & Styling Findings (Verified in Code)
- **Theme files:** `core/designsystem/Theme.kt` currently defines both `DarkColorScheme` and `LightColorScheme`, plus an animated `themeMode: ThemeMode = ThemeMode.SYSTEM` toggle.
- **Launch flash defect (verified):** `app/src/main/res/values/themes.xml` uses `android:Theme.Material.Light.NoActionBar`, producing a white launch background before Compose draws `#0B0B10`.
- **System bars:** `MainActivity.kt` switches status/navigation bar icon brightness dynamically via `isSystemInDarkTheme()` and `state.themeMode`. Permanent dark mode simplifies this cleanly to always `SystemBarStyle.dark(Color.TRANSPARENT)`.
- **Palette alignment:** Existing `DarkColorScheme` already uses `#0B0B10` (bg), `#14141D` (surface), `#8B7CFF` (primary), while the official Phase 5 palette refines elevated surface (`#1C1B28`), lavender accent (`#B4A9FF`), primary text (`#F5F3FF`), and secondary text (`#A5A1B5`).
- **Component fragmentation:** Corner radii vary ad-hoc (`6.dp`, `8.dp`, `12.dp`, `14.dp`, `16.dp`, `20.dp`); spacing uses arbitrary values and `Spacer(Modifier.padding(4.dp))` instead of `width(8.dp)`.
- **UI library baseline:** Material 3 Compose BOM `2026.06.01` + `material-icons-extended` already present — **no new dependencies required**.
- **Compose previews & UI tests:** Zero `@Preview` catalog or Compose UI instrumentation tests currently exist (only `DatabaseMigrationTest` in `androidTest`).

## 2. Core UX Problems Confirmed
1. **Box-heavy Dashboard (`DashboardScreen.kt`):** Stacked bordered boxes (Profile card, Connected Devices card, 4 metric boxes, 3 duplicate quick-action chips, Simulator button, Empty Alerts card) create fatigue and clutter.
2. **Wrong quick-action icons (`DASH-02`, verified OPEN):** `"Alerts"` uses `Icons.Outlined.Tag`; `"Alarm"` uses `Icons.Outlined.History`.
3. **Dated Settings screen (`UI-01`, verified OPEN):** Giant stacked full-width `OutlinedButton`s and raw ALL-CAPS `FilterChip` enum labels (`LIGHT`, `DARK`, `SYSTEM`) instead of grouped list rows with icons, subtitles, and chevrons.
4. **Empty Devices card (`SET-02`, verified OPEN):** Renders blank space inside the card when `devices` is empty.
5. **Slider persistence churn (`NSET-01`, verified OPEN):** `NotificationSettingsScreen` writes Room + sync updates on every `onValueChange` drag pixel instead of `onValueChangeFinished`.
6. **Raw enum text in badges (`UI-01`, verified OPEN):** `PriorityBadge` and `AlertStatusChip` display `CRITICAL`, `ALERTING`, `ACKNOWLEDGED` in ALL CAPS.
7. **Redundant back arrows on top-level tabs:** `MeetingProfiles`, `Alerts`, `History`, `Settings` render back arrows even though they are bottom-bar roots.
8. **Deprecated `hiltViewModel()` import:** `androidx.hilt.navigation.compose` emits compiler warnings (cleanup optional, zero runtime risk).

## 3. Preservation Commitments
No changes to MVVM/Clean boundaries, Hilt DI, repositories, Room schema/migrations, Firebase Auth/Firestore/Functions/rules, `SyncWorker`, `PendingSyncEntity`, tombstones, WorkManager, FCM, notification channels, deep links, detection engine, or `prod`/`staging` flavors.
