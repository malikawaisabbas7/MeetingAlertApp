# Architecture Decision Records (ADRs) — Meeting Alert

## ADR-001: Android-First, Chrome Extension Second
- **Decision:** Build the complete native Android MVP before the Chrome Extension.
- **Rationale:** Establishes user identity, profile/keyword configuration, alert lifecycle, and persistence first, while keeping all detection/event contracts decoupled for Phase 2.

## ADR-002: Jetpack Compose + Material 3 with Clean Architecture (MVVM)
- **Decision:** Use Jetpack Compose, Material 3, Hilt, and `Presentation -> Domain <- Data`.
- **Rationale:** Pure Kotlin domain layer enables unit testing without Android/Firebase dependencies and clean 1:1 porting of detection rules to TypeScript.

## ADR-003: Local-First Persistence (Room + DataStore) + WorkManager Sync
- **Decision:** Room is the single source of truth for structured entities; DataStore holds lightweight preferences; `PendingSyncEntity` + WorkManager handles Firestore sync.
- **Rationale:** App remains fully functional offline; prevents data loss and avoids blocking UI on network latency.

## ADR-004: Honest Monitoring Status & Debug-Only Event Simulator
- **Decision:** Never fake live Google Meet monitoring on Android. Show `"Desktop extension not connected"` in production; provide a debug-only (`BuildConfig.DEBUG`) Event Simulator for testing.
- **Rationale:** Maintains user trust, privacy compliance, and clear separation between test tooling and production features.

## ADR-005: Separate Confidence Score and Priority/Urgency
- **Decision:** Model `confidenceScore` (0–100 match certainty) independently from `AlertPriority` (`CRITICAL`, `HIGH`, `MEDIUM`, `LOW`).
- **Rationale:** A direct request ("Awais, explain your project") with a slight ASR typo is still `CRITICAL`, whereas an exact match of a generic topic ("Android") in passing is `MEDIUM` or `LOW`.
