# Notification Deep Linking — Meeting Alert

---

## 1. Intent & PendingIntent Contract
- `AlertNotificationManager.showMentionAlert()` creates a `MainActivity` `PendingIntent` (`FLAG_UPDATE_CURRENT | FLAG_IMMUTABLE`, request code `event.eventId.hashCode()`) with:
  - `flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP`
  - `putExtra(AlertNotificationManager.EXTRA_EVENT_ID, event.eventId)`

## 2. Lifecycle Handling (`MainActivity.kt` & `AlertsScreen.kt`)
- **Terminated / Cold Start:** `MainActivity.onCreate()` calls `extractDeepLink(intent)` and stores `pendingDeepLinkEventId`.
- **Running / Backgrounded:** `MainActivity.onNewIntent(intent)` updates `intent` and calls `extractDeepLink(intent)`.
- **Navigation:** `MeetingAlertRoot` observes `deepLinkEventId` alongside `state.isReady && state.onboardingCompleted && state.isAuthenticated`, navigating to `NavRoute.Alerts.route` with `launchSingleTop = true` (prevents duplicate back-stack destinations).
- **Detail Opening:** `AlertsScreen` matches `events.find { it.eventId == deepLinkEventId }` (strictly scoped to the authenticated user's Room events), opens its detail `ModalBottomSheet`, and clears `pendingDeepLinkEventId` via `onDeepLinkConsumed()`. If the event is missing, deleted, or expired, it consumes the deep link gracefully without crashing.
