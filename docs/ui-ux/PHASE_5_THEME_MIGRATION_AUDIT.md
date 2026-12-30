# Phase 5 Stage A — Permanent Dark Theme Migration Audit

> **Status:** Read-Only Audit Complete  
> **Decision:** **Obsidian & Luminous Iris — Permanent Dark Theme Only** (no Light / Dark / System selector, no light fallback).

## 1. Current Theme Touchpoints (Verified via Source Scan)
| File | Current Usage | Safe Migration Plan |
|---|---|---|
| `core/designsystem/Theme.kt` | Defines `DarkColorScheme`, `LightColorScheme`, `themeMode` param, `isSystemInDarkTheme()`. | Remove `LightColorScheme` and `themeMode` branching; always supply `DarkColorScheme`. |
| `app/src/main/res/values/themes.xml` | `parent="android:Theme.Material.Light.NoActionBar"` (**causes white cold-start flash**). | Switch parent to `android:Theme.Material.NoActionBar` + `android:windowBackground` = `#0B0B10` + dark status/nav bar defaults. |
| `MainActivity.kt` | Computes `useDarkIcons` from `isSystemInDarkTheme()` + `state.themeMode`. | Always use `SystemBarStyle.dark(Color.TRANSPARENT)` for both status and navigation bars; remove `themeMode` from `MainAppState` if unused by UI. |
| `SettingsScreen.kt` | Displays `ThemeMode.entries` `FilterChip` selector (`LIGHT`/`DARK`/`SYSTEM`) + `setTheme()`. | Remove Theme selector card and `setTheme()` call completely. |
| `UserPreferencesDataStore.kt` | Stores `"theme_mode"` string key, defaults to `ThemeMode.SYSTEM`. | **Do NOT delete the DataStore key** (no destructive migration). Existing users' stored `"LIGHT"`/`"SYSTEM"`/`"DARK"` values are harmlessly ignored because `MeetingAlertTheme` always renders dark. Keep `themeMode` read-only/deprecated for zero breaking changes or drop only if safe. |
| `Repositories.kt` / `RepositoryImpls.kt` / `Enums.kt` | `PreferencesRepository.themeMode`, `setThemeMode()`, `enum class ThemeMode`. | Keep interface/enum untouched OR mark `@Deprecated` so existing tests/imports never break unnecessarily. |

## 2. Migration Risk Assessment
- **Risk: LOW.** Zero Room schema changes, zero Firebase changes, zero DataStore key deletions.
- **Old preference safety:** Even if a device previously saved `theme_mode = "LIGHT"`, reopening the app after Stage B will render pure `Obsidian & Luminous Iris` dark mode immediately—zero light flash (once `themes.xml` is updated too).
