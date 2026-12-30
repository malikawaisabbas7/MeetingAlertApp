# Phase 5 Stage A — Design System Proposal (`Obsidian & Luminous Iris`)

## 1. Color Tokens (Permanent Dark Theme Only)
| Token | Hex | Role |
|---|---|---|
| `Background` | `#0B0B10` | App canvas & window launch background |
| `Surface` | `#14141D` | Primary cards, bottom bar, top bar |
| `SurfaceElevated` | `#1C1B28` | Inputs, dialogs, bottom sheets, active cards |
| `SurfaceHighest` | `#242334` | Pressed/selected subtle containers |
| `PrimaryViolet` | `#8B7CFF` | Primary CTA, active tab, key highlights |
| `LavenderAccent` | `#B4A9FF` | Secondary links, subtle icon accents |
| `PrimaryContainer` | `#231F42` | Tinted violet badges/hero wash |
| `TextPrimary` | `#F5F3FF` | Headlines, body, active labels |
| `TextSecondary` | `#A5A1B5` | Subtitles, metadata, inactive icons |
| `Border` | `#272636` | Hairline `1.dp` card borders |
| `Divider` | `#1E1D2B` | Hairline dividers inside grouped cards |
| `Success` | `#10B981` | Resolved / ready states |
| `Warning` | `#F59E0B` | Snoozed / high-attention states |
| `Error` | `#EF4444` | Critical / destructive actions |
| `Info` | `#60A5FA` | Acknowledged / informational states |

## 2. Spacing Scale (`MeetingAlertSpacing`)
`xxs = 4.dp`, `xs = 8.dp`, `sm = 12.dp`, `md = 16.dp`, `lg = 20.dp`, `xl = 24.dp`, `xxl = 32.dp`.

## 3. Shape Scale (`MeetingAlertShapes`)
- `Chip / Badge`: `RoundedCornerShape(999.dp)` (pill)
- `Small / Inputs / Buttons`: `RoundedCornerShape(12.dp)`
- `Cards`: `RoundedCornerShape(16.dp)`
- `Dialogs / Sheets`: `RoundedCornerShape(20.dp)`

## 4. Typography
- Consistent Material 3 scale with `fontFeatureSettings = "tnum"` on numeric stats & badges.
- **No arbitrary `sp` overrides** inside screens; use `display/headline/title/body/label` tokens.
- **Title-case** all user-visible priority/status labels (`Critical`, `High`, `Medium`, `Low`, `Alerting`, `Acknowledged`, `Snoozed`, `Resolved`, `Dismissed`, `Expired`).

## 5. Accessibility & Interaction Standards
- Minimum `48.dp` touch targets for icon buttons & list rows.
- Every icon-only button provides a descriptive `contentDescription`.
- Status badges pair color with text (and icon where helpful) — never color alone.
- Subtle `150–220ms` state animations only; zero flashy glows or heavy blur.
