# System Architecture — Meeting Alert

## 1. Multi-Platform Ecosystem
Meeting Alert is designed as a unified system with four logical components:

```
+-----------------------+       +-------------------------+
|   Chrome Extension    |       |   Android Application   |
|  (Future Release 2)   |       |     (Current MVP)       |
| - Meet/Teams/Zoom DOM |       | - Profiles & Keywords   |
| - Caption Observer    |       | - Smart Alarm & Alerts  |
| - Shared Engine (TS)  |       | - History & Settings    |
| - Desktop Notifs      |       | - Local-First Room DB   |
+-----------+-----------+       +------------+------------+
            |                                ^
            v                                | (FCM Push + Sync)
+--------------------------------------------+------------+
|                 Firebase Shared Backend                 |
| - Firebase Auth (Identity & Ownership)                  |
| - Cloud Firestore (Profiles, Keywords, Sessions, Events)|
| - Firebase Cloud Messaging (Cross-device Alert Push)    |
+---------------------------------------------------------+
```

## 2. Responsibility Boundaries
- **Chrome Extension (Future):** Observes live captions in browser, normalizes text, runs the detection & scoring engine, shows desktop notifications, and writes qualifying `MentionEvent` + `MeetingSession` metadata to Firestore.
- **Android App (MVP):** Manages user identity, meeting profiles, keywords, alert policies, smart alarm repetition, alert lifecycle (`Acknowledge` / `Snooze` / `Resolve` / `Dismiss`), meeting history, and device FCM registration.
- **Firebase Backend:** Single source of truth for cross-device synchronization, authentication, and push delivery.

## 3. Privacy & Data Minimization
- Raw meeting transcripts are **never** uploaded to Firebase.
- Only qualifying `MentionEvent` records (and optional, user-permitted short caption context snippets) are persisted and synced.
- Android MVP does **not** access the microphone or run background audio capture.
