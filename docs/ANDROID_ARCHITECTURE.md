# Android Architecture — Meeting Alert

## 1. Architectural Pattern
- **MVVM + Clean Architecture** with strict unidirectional dependency flow:
  `Presentation -> Domain <- Data`
- **Domain Layer (`domain/`):** Pure Kotlin models, repository interfaces, use cases, and the rule-based detection/scoring engine. Zero dependencies on Android UI, Room, or Firebase SDKs.
- **Data Layer (`data/`):**
  - `local/`: Room database, DAOs, entities, and DataStore preferences.
  - `remote/`: Firebase Auth, Firestore data sources, and FCM token management.
  - `mapper/`: Bidirectional mappers between Room entities, Firestore DTOs, and Domain models.
  - `repository/`: Local-first repository implementations that write to Room immediately and enqueue `PendingSyncEntity` tasks for WorkManager.
- **Presentation Layer (`presentation/`):** Jetpack Compose screens, immutable `UiState` data classes, sealed `UiEvent` / action intents, and Hilt-injected `ViewModel`s exposing `StateFlow`.

## 2. Package Structure
```
com.meetingalert.app
├── MeetingAlertApp.kt
├── MainActivity.kt
├── core/
│   ├── common/          # Result wrappers, dispatchers, date/time utilities
│   ├── designsystem/    # Theme, Color, Type, Shape, reusable Compose components
│   ├── navigation/      # Type-safe / route-based Navigation Compose graph
│   └── permissions/     # Notification permission helpers
├── domain/
│   ├── model/           # Pure Kotlin domain models & enums
│   ├── repository/      # Repository interfaces
│   ├── usecase/         # Focused business use cases
│   └── detection/       # TextNormalizer, Matchers, ContextClassifier, Scorer
├── data/
│   ├── local/
│   │   ├── database/    # MeetingAlertDatabase & migrations
│   │   ├── dao/         # Room DAOs with Flow queries
│   │   ├── entity/      # Room entities with foreign keys & indexes
│   │   └── datastore/   # UserPreferencesDataStore
│   ├── remote/
│   │   └── firebase/    # Auth, Firestore, FCM token data sources
│   ├── mapper/          # Entity <-> Domain <-> DTO mappers
│   ├── repository/      # Offline-first repository implementations
│   └── sync/            # WorkManager SyncWorker & conflict resolution
├── presentation/
│   ├── onboarding/
│   ├── auth/
│   ├── dashboard/
│   ├── profile/
│   ├── meetingprofiles/
│   ├── keywords/
│   ├── alerts/
│   ├── history/
│   ├── settings/
│   └── simulator/       # Debug-only event simulator UI & generator
├── notifications/       # AlertNotificationManager, RepetitionScheduler, ActionReceiver
├── messaging/           # MeetingAlertMessagingService (FCM)
└── di/                  # Hilt modules (App, Database, Firebase, Repository)
```

## 3. State & Concurrency Rules
- `StateFlow` in ViewModels collected with `collectAsStateWithLifecycle()`.
- Structured concurrency via `viewModelScope` and injected `DispatcherProvider`.
- No business logic inside `@Composable` functions or `MainActivity`.
