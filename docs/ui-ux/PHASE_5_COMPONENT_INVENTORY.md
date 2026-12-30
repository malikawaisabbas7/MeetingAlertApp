# Phase 5 Stage A — Component Inventory

> **Status:** Read-Only Audit Complete

## Existing Reusable Components
| Component | Location | Current Assessment | Phase 5 Action |
|---|---|---|---|
| `MeetingAlertTheme`, `MeetingAlertColors`, `MeetingAlertShapes`, `MeetingAlertTypography` | `core/designsystem/Theme.kt` | Has both light & dark schemes; inconsistent radii/alpha usage. | Convert to **permanent dark-only** `Obsidian & Luminous Iris` tokens + spacing object. |
| `subtleCardBorder()` | `core/designsystem/Components.kt` | Uses `outline` (`#272736`). | Keep as hairline token helper (`1.dp`). |
| `PriorityBadge` | `core/designsystem/Components.kt` | Renders raw ALL-CAPS (`CRITICAL`, etc.). | Convert to **title-case** refined pill with semantic dot/tint. |
| `AlertStatusChip` | `core/designsystem/Components.kt` | Renders raw ALL-CAPS (`ALERTING`, etc.). | Convert to **title-case** refined pill with icon/color pairing (accessibility). |
| `ConnectedEcosystemCard` | `core/designsystem/Components.kt` | Too tall/boxy on Dashboard. | Keep compact variant / inline status pill for Dashboard; full row for Settings. |
| `MonitoringStatusBanner` | `core/designsystem/Components.kt` | Good semantic mapping; slightly heavy border. | Refine surface alpha & typography. |
| `EmptyStateCard` | `core/designsystem/Components.kt` | Clean foundation. | Soften border, add subtle circular icon badge. |
| `LoadingStateView`, `ErrorStateBanner`, `ConfirmActionDialog` | `core/designsystem/Components.kt` | Functional. | Align shapes/colors to Phase 5 tokens. |
| `AuthScreenContainer`, `AuthBrandHeader`, `AuthenticationTextField`, `PasswordTextField`, `PrimaryAuthButton`, `AuthErrorMessage`, `AuthInfoBanner`, `LocalDevModeCard` | `presentation/auth/AuthComponents.kt` | Well-structured, recently unified in Stage B/C. | Reuse & align tokens with main design system (no duplication). |

## New Shared Components Proposed (Minimal, High-Value)
- `SectionHeader(title, actionLabel?, onAction?)` — consistent uppercase-subtle or title-case section label with optional trailing link.
- `SettingsGroupCard { ... }` & `SettingsRow(icon, title, subtitle?, trailing?, onClick)` — replaces stacked `OutlinedButton`s across Settings & Notification Settings.
- `StatTile(label, value, accentColor, onClick)` — compact tabular-num metric tile for Dashboard.
- `StatusDotPill(label, color, icon?)` — compact inline status indicator pairing color + text/icon.
