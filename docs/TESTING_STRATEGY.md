# Testing Strategy — Meeting Alert

## 1. Unit Tests (`src/test/`)
- **Domain Detection Engine:** `TextNormalizer`, `ExactMatcher`, `FuzzyMatcher`, `ContextClassifier`, `ConfidenceScorer`, `PriorityEvaluator`, `DuplicateEventDetector`.
- **Alert Lifecycle:** State transitions (`DETECTED` -> `ALERTING` -> `ACKNOWLEDGED` -> `RESOLVED`, `SNOOZED`, `DISMISSED`).
- **Validation:** User profile, meeting profile, and keyword validation rules.
- **ViewModels:** StateFlow emissions using `kotlinx-coroutines-test` and fake repositories.

## 2. Database & Integration Tests (`src/androidTest/` & Robolectric/Room)
- Room CRUD, foreign key cascades (`MeetingProfile` -> `Keyword`, `MeetingSession` -> `MentionEvent`), and Flow emissions.
- Repository offline-first writes + `PendingSyncEntity` enqueueing.

## 3. UI Tests (`src/androidTest/`)
- Compose UI tests for Onboarding, Meeting Profile creation, Alert Acknowledge/Resolve actions, and Navigation.

## 4. Verification Gates
- `./gradlew testDebugUnitTest`
- `./gradlew lintDebug`
- `./gradlew assembleDebug`
- Connected device / emulator tests when available (`./gradlew connectedDebugAndroidTest`).
