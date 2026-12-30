# Software Requirements Specification (SRS) — Meeting Alert

## 1. Functional Requirements

### FR-1: Onboarding & Permissions
- Multi-step onboarding: Welcome, Product Introduction, How It Works (Android + future Chrome Extension), Notification Permission explanation, Account Setup, Initial Profile Configuration.
- Must clearly state that live desktop meeting detection requires the future Chrome Extension.

### FR-2: Authentication
- Email/password registration, login, logout, password reset, session persistence via Firebase Auth.
- Explicit loading, empty, success, and error states.
- When Firebase configuration is missing, provide a clearly labeled development-only local session mode.

### FR-3: User Profile
- Store `fullName`, `preferredName`, `aliases` (list), `rollNumber`, `employeeId`, `email`.
- Support editing and clearing optional fields without forcing unnecessary personal data.

### FR-4: Meeting Profiles
- CRUD + Duplicate + Activate/Deactivate operations.
- Fields: `name`, `description`, `meetingTopic`, `participantName`, `aliases`, `identifier` (roll number / employee ID), `expectedContribution`, `defaultPriority`, `isEnabled`, `isActive`.

### FR-5: Keyword Management
- Scoped to a Meeting Profile.
- Fields: `value`, `category` (`NAME`, `ALIAS`, `IDENTIFIER`, `TOPIC`, `PROJECT`, `TECHNICAL_TERM`, `PHRASE`, `CUSTOM`), `matchingMode` (`EXACT`, `CASE_INSENSITIVE`, `FUZZY`, `PHRASE`), `priority` (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`), `isEnabled`.

### FR-6: Detection & Scoring Domain Engine
- Pure Kotlin domain modules (`TextNormalizer`, `ExactMatcher`, `FuzzyMatcher`, `ContextClassifier`, `ConfidenceScorer`, `PriorityEvaluator`, `DuplicateEventDetector`).
- Distinguishes **confidence** (how certain the match is) from **urgency/priority** (e.g., direct request vs. incidental topic mention).

### FR-7: Alert Lifecycle & Smart Alarm
- States: `DETECTED`, `ALERTING`, `ACKNOWLEDGED`, `SNOOZED`, `RESOLVED`, `DISMISSED`, `EXPIRED`.
- Separate **Acknowledge** (received alert, stop repetition) and **Resolve** (discussion/task completed).
- Configurable sound, vibration, repeat interval (default 30s, 60s), max repetitions, escalation, and quiet hours.
- Notification actions for Acknowledge, Snooze, and Dismiss.

### FR-8: Meeting History
- List past `MeetingSession` records with profile used, start/end time, duration, mention/acknowledged/resolved counts, and monitoring health.
- Drill-down into session's `MentionEvent` list with filters (date, profile, priority, status).

### FR-9: Settings & Privacy
- Theme selection (Light, Dark, System).
- Notification settings & test notification.
- Connected devices list, data retention controls, account deletion, privacy policy summary.

## 2. Non-Functional Requirements
- **Architecture:** MVVM + Clean Architecture (`Presentation -> Domain <- Data`), Hilt DI, Jetpack Compose + Material 3.
- **Offline-First:** Room + DataStore as local source of truth; WorkManager sync queue (`PendingSyncEntity`) for Firestore.
- **Security & Privacy:** No microphone permission, no unnecessary caption retention, user-scoped Firestore rules, no hardcoded secrets.
- **Testability:** Unit tests for domain, mappers, ViewModels, and repositories; Room instrumentation/JVM tests; Compose UI tests.
