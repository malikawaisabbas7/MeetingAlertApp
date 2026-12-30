# Meeting Alert

<p align="center">
&#x20; <strong>Never miss what matters in your meetings.</strong>
</p>

<p align="center">
&#x20; A native Android meeting alert application built with Kotlin, Jetpack Compose, Firebase, Room Database, and MVVM Clean Architecture.
</p>

<p align="center">
&#x20; <img src="[https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android\&logoColor=white)" alt="Android" />
&#x20; <img src="[https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin&logoColor=white](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin\&logoColor=white)" alt="Kotlin" />
&#x20; <img src="[https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose\&logoColor=white)" alt="Jetpack Compose" />
&#x20; <img src="[https://img.shields.io/badge/Architecture-MVVM%20%2B%20Clean%20Architecture-blue](https://img.shields.io/badge/Architecture-MVVM%20%2B%20Clean%20Architecture-blue)" alt="Architecture" />
&#x20; <img src="[https://img.shields.io/badge/Backend-Firebase-FFCA28?logo=firebase&logoColor=black](https://img.shields.io/badge/Backend-Firebase-FFCA28?logo=firebase\&logoColor=black)" alt="Firebase" />
&#x20; <img src="[https://img.shields.io/badge/Status-In%20Development-orange](https://img.shields.io/badge/Status-In%20Development-orange)" alt="Development status" />
</p>

---

## Overview

**Meeting Alert** is an Android application designed to help users stay aware of important topics and information during online meetings.

Instead of requiring users to continuously monitor everything happening in a meeting, the application is being developed around configurable profiles, keywords, and intelligent alert policies.

The initial integration focus is Google Meet, with an Android-first approach and a future desktop browser extension planned.

The goal is simple:

> Help users recognize the meeting information that matters to them without compromising their privacy.

## Key Features

### Personalized Meeting Profiles

- Create and manage meeting profiles.
- Configure personal identifiers and aliases.
- Organize monitoring preferences around different contexts.
- Select and manage the active profile.

### Keyword-Based Monitoring

- Configure keywords that matter to you.
- Organize keywords within profiles.
- Support personalized matching preferences.
- Build a more focused meeting-awareness experience.

### Smart Alert Management

- Centralized alert management.
- Configurable notification preferences.
- Sound and vibration settings.
- Quiet hours and repeat policies.
- Alert history and detail views.

### Device Management

- Register and manage connected devices.
- Track device notification readiness.
- Support Firebase Cloud Messaging-based delivery.

### Activity History

- Review previous alert activity.
- Access alert details.
- Maintain a history of relevant events.

### Privacy-Focused Design

- No microphone recording.
- No hidden caption scraping on Android.
- Clear separation between user data and device information.
- Authenticated access to user-specific backend data.

## Screenshots

The application uses a dedicated dark visual identity called **Obsidian & Luminous Iris**.

<p align="center">
&#x20; \<em>Application screenshots will be added here as the interface and release documentation are finalized.\</em>
</p>

\<!-- Add verified screenshots here before publishing.
Example:
![Dashboard]\(docs/ui-ux/audit_screenshots/dashboard.png)
![Settings]\(docs/ui-ux/audit_screenshots/e_settings_main.png)
\-->

## Technology Stack

| Technology               | Purpose                                       |
| ------------------------ | --------------------------------------------- |
| Kotlin                   | Primary programming language                  |
| Jetpack Compose          | Declarative Android UI                        |
| Material 3               | UI components and design system               |
| MVVM                     | Presentation architecture                     |
| Clean Architecture       | Separation of application responsibilities    |
| Hilt                     | Dependency injection                          |
| Room Database            | Local persistence                             |
| DataStore                | Application preferences                       |
| WorkManager              | Background work scheduling                    |
| Firebase Authentication  | User authentication                           |
| Cloud Firestore          | Cloud-based application data                  |
| Firebase Cloud Messaging | Push notification delivery                    |
| Firebase Cloud Functions | Backend processing and notification workflows |
| Gradle                   | Build automation                              |

## Architecture

Meeting Alert follows **MVVM with Clean Architecture principles** to improve maintainability, testability, and separation of concerns.

The application separates responsibilities into three main layers:

```text
Presentation Layer
       |
       |  Jetpack Compose
       |  ViewModels
       |  UI State
       |
       v
Domain Layer
       |
       |  Use Cases
       |  Business Rules
       |  Repository Contracts
       |
       v
Data Layer
       |
       |  Repository Implementations
       |  Room Database
       |  DataStore
       |  Firebase Services
       |
       v
External Services
       |
       |  Firebase Authentication
       |  Cloud Firestore
       |  Firebase Cloud Messaging
       |  Cloud Functions
```

### Architectural Principles

- Separation of UI, business logic, and data responsibilities.
- Dependency injection using Hilt.
- Repository-based data access.
- Reactive UI state management.
- Local persistence through Room.
- Cloud synchronization through Firebase.
- Testable business logic and backend workflows.

## Backend & Notification Workflow

The backend uses Firebase Cloud Functions to process notification-related events and coordinate device delivery.

The notification workflow includes:

1. Receiving and validating relevant backend events.
2. Identifying eligible registered devices.
3. Creating deterministic delivery records.
4. Claiming delivery work transactionally.
5. Sending notifications through Firebase Cloud Messaging.
6. Recording delivery outcomes.
7. Retrying eligible failed deliveries.
8. Recovering unfinished delivery operations.

The implementation also includes safeguards against duplicate processing and mechanisms for recovering interrupted delivery attempts.

## Project Configuration

### Prerequisites

Before running the project, make sure you have:

- Android Studio.
- Android SDK and a compatible JDK.
- Git.
- A configured Firebase project.
- Firebase Android application configuration.

### Clone the Repository

```bash
git clone https://github.com/malikawaisabbas7/MeetingAlertApp.git
cd MeetingAlertApp
```

### Firebase Configuration

1. Create or configure a Firebase project.
2. Register the appropriate Android application in Firebase.
3. Configure Firebase Authentication.
4. Enable Cloud Firestore.
5. Configure Firebase Cloud Messaging.
6. Configure the Cloud Functions environment.
7. Place the appropriate `google-services.json` file in the relevant Android application module.
8. Configure any required local environment values without committing private credentials.

**Important:** Never commit service-account credentials, private keys, signing files, or other sensitive configuration to GitHub.

### Build the Android Application

Open the project in Android Studio and allow Gradle synchronization to complete.

You can also build from the terminal:

```bash
./gradlew assembleDebug
```

On Windows:

```powershell
.\gradlew.bat assembleDebug
```

Run the application on a compatible Android emulator or physical device.

## Backend Development

The Firebase Cloud Functions source is maintained in the `functions` directory.

Install dependencies:

```bash
cd functions
npm install
```

Build the backend:

```bash
npm run build
```

Run backend tests:

```bash
npm test
```

For Firestore emulator-based tests, configure the Firebase Emulator Suite and run the project's emulator test workflow.

## Testing & Quality

Testing is an important part of the development process.

The project includes automated backend tests covering areas such as:

- Notification delivery workflows.
- Duplicate delivery prevention.
- Retry and recovery behavior.
- Invalid device-token handling.
- Firestore ownership isolation.
- Authentication and access restrictions.
- Notification state validation.

Android application testing should additionally cover:

- UI behavior and navigation.
- Profile and keyword management.
- Notification permissions.
- Background execution.
- Device registration.
- Different Android versions and device configurations.

## Security & Privacy

Security is treated as an important part of the application's development.

Current design and implementation considerations include:

- Firebase Authentication for authenticated access.
- Firestore security rules for user data isolation.
- Backend-side validation of notification workflows.
- Restricted client access to backend delivery records.
- Protection against unauthorized cross-user operations.
- Keeping sensitive configuration outside version control.

The application is designed without microphone recording or hidden caption scraping on Android.

## Development Roadmap

| Area                     | Direction                                    |
| ------------------------ | -------------------------------------------- |
| Android application      | Primary development platform                 |
| Google Meet              | Initial meeting integration focus            |
| Keyword monitoring       | Personalized meeting awareness               |
| Notification system      | Smart and configurable alerts                |
| Backend                  | Firebase-based event and delivery processing |
| Desktop extension        | Planned future development                   |
| Audio-based capabilities | Future exploration                           |

## Repository Structure

The project includes Android application code, Firebase backend code, configuration files, automated tests, and development documentation.

```text
MeetingAlertApp/
│
├── app/
│   └── src/
│       ├── main/
│       └── debug/
│
├── functions/
│   ├── src/
│   └── test/
│
├── docs/
│   └── ui-ux/
│
├── firestore.rules
├── firestore.indexes.json
├── firebase.json
├── build.gradle.kts
├── settings.gradle.kts
└── README.md
```

*This is a high-level overview; individual module contents may evolve as development progresses.*

## Contributing

Meeting Alert is under active development.

Contributions, suggestions, and technical feedback are welcome.

If you would like to contribute:

1. Fork the repository.
2. Create a feature branch.
3. Implement and test your changes.
4. Submit a pull request with a clear description.

Please avoid including personal data, production credentials, or private configuration in issues and pull requests.

## License

The licensing terms for this project have not yet been specified.

## Author

**Awais Abbas**

Android Developer | Kotlin | Jetpack Compose | Firebase

- GitHub: [@malikawaisabbas7](https://github.com/malikawaisabbas7)
- LinkedIn: [Awais Abbas](https://www.linkedin.com/in/awaisabbas7/)
- Portfolio: [Awais Abbas](https://awaisabbas.vercel.app/)

---

<p align="center">   <strong>Meeting Alert</strong>   <br />   Stay focused. Stay informed. Never miss what matters. </p>
