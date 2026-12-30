# Stage A — Navigation Map

> **Status:** Complete (Read-Only Discovery — No Application Code Modified)  
> **Source:** `MainActivity.kt`, `NavRoutes.kt`

---

## 1. Navigation Flow Diagram

```mermaid
flowchart TD
    Launch["App Launch (MainActivity)"] --> Ready{"MainAppState.isReady"}
    Ready -- false --> Loading["LoadingStateView"]
    Ready -- true --> StartGate{"Start Destination"}

    StartGate -- "!onboardingCompleted" --> Onboarding["onboarding"]
    StartGate -- "!isAuthenticated" --> SignIn["auth (SignInScreen)"]
    StartGate -- "authenticated" --> Dashboard["dashboard (Home Tab)"]

    Onboarding -- "Finish / Skip" --> SignIn
    SignIn -- "Register" --> Register["auth/register"]
    SignIn -- "Forgot Password?" --> Forgot["auth/forgot_password"]
    Register -- "Back / Sign In" --> SignIn
    Forgot -- "Back / Sign In" --> SignIn
    SignIn -- "Success / Local Dev (Debug)" --> Dashboard
    Register -- "Success + Profile Saved" --> Dashboard

    subgraph Tabs["Bottom Navigation Bar (navigateToTab)"]
        Dashboard
        Profiles["meeting_profiles"]
        Alerts["alerts"]
        History["history"]
        Settings["settings"]
    end

    Dashboard -- "Avatar" --> UserProfile["user_profile"]
    Dashboard -- "Bell" --> NotifSettings["notification_settings"]
    Dashboard -- "Debug Only" --> Simulator["simulator (if BuildConfig.DEBUG)"]
    Dashboard -- "Active Profile / Set Up" --> Profiles
    Dashboard -- "View All / Metrics" --> Alerts

    Profiles -- "Manage Keywords" --> Keywords["keywords/{profileId}"]
    History -- "Open Session" --> SessionDetail["history/{sessionId}"]
    Settings -- "Manage Profile" --> UserProfile
    Settings -- "Notification Policy" --> NotifSettings
    Settings -- "Sign Out / Delete Account" --> SignIn
```

---

## 2. Bottom Navigation Tabs & `navigateToTab()` Behavior

| Tab Label | Route | Pop Behavior | Back Button (`onBack`) |
|---|---|---|---|
| **Home** | `dashboard` | `popBackStack("dashboard", inclusive = false)` (fallback: navigate with `launchSingleTop = true`) | System Back exits app |
| **Profiles** | `meeting_profiles` | `popUpTo("dashboard") { saveState = true; inclusive = false }`, `launchSingleTop = true`, `restoreState = true` | `navigateToTab("dashboard")` |
| **Alerts** | `alerts` | Same as above | `navigateToTab("dashboard")` |
| **History** | `history` | Same as above | `navigateToTab("dashboard")` |
| **Settings** | `settings` | Same as above | `navigateToTab("dashboard")` |

---

## 3. Navigation Findings & Risks to Verify in QA
1. **Previously reported defect (fixed in Stage C/UI pass — must be retested on device):**
   - `Dashboard → Active Profile → Set Up → Meeting Profiles → Home` previously pushed `meeting_profiles` onto `dashboard`'s back stack, causing `Home` to restore `meeting_profiles`. Fixed via `navigateToTab()`. Needs physical-device confirmation on `TECNO LD7`.
2. **Deep-link timing risk (`MainActivity.kt`):**
   - `LaunchedEffect(deepLinkEventId, state.isReady, state.onboardingCompleted, state.isAuthenticated)` navigates to `NavRoute.Alerts.route` when authenticated. Must test cold-start terminated app, backgrounded app, foreground app, missing event ID, and wrong-user event ID.
3. **Top-level tab `TopAppBar` back arrows:**
   - Bottom-tab root screens (`MeetingProfiles`, `Alerts`, `History`, `Settings`) still render back arrow icons in their top bars even though they are root tabs. Functional behavior now routes to `Dashboard`, but UX should be reviewed during the later UI/UX polish stage.
4. **Auth back-stack cleanup on sign-out / delete:**
   - `onSignedOut` uses `popUpTo(0) { inclusive = true }` — verify pressing system Back on Sign In after signing out does **not** return to Settings/Dashboard.
5. **Debug-only Simulator route:**
   - `composable(NavRoute.Simulator.route)` is wrapped in `if (BuildConfig.DEBUG)` — verify it is unreachable in `prodRelease` / release builds.
6. **No duplicate or orphaned routes detected:** All 14 `NavRoute` definitions map to reachable composables (13 in release, 14 in debug).
