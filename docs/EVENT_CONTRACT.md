# Shared Event Contract (v1) — Meeting Alert

## 1. Purpose
Defines the versioned JSON/DTO schema shared between the future **Chrome Extension (TypeScript)**, **Firebase Firestore / FCM**, and the **Android Application (Kotlin)**.

## 2. MentionEvent Schema (`schemaVersion = 1`)
```json
{
  "schemaVersion": 1,
  "eventId": "evt_01J9X...",
  "userId": "firebase_uid",
  "sessionId": "ses_01J9X...",
  "profileId": "prof_01J9X...",
  "platform": "GOOGLE_MEET",
  "matchedKeyword": "Awais",
  "category": "DIRECT_REQUEST",
  "priority": "CRITICAL",
  "confidenceScore": 95,
  "captionContext": "Awais, please explain your project.",
  "detectedAt": "2026-12-21T07:42:30Z",
  "status": "ALERTING",
  "source": "CHROME_EXTENSION"
}
```

## 3. Enumerations
- **`platform`**: `GOOGLE_MEET`, `MICROSOFT_TEAMS`, `ZOOM`, `OTHER`, `SIMULATOR`
- **`category`**: `DIRECT_REQUEST`, `NAME_MENTION`, `IDENTIFIER_MENTION`, `TOPIC_DISCUSSION`, `TASK_ASSIGNMENT`, `GENERAL_MENTION`
- **`priority`**: `CRITICAL`, `HIGH`, `MEDIUM`, `LOW`
- **`status`**: `DETECTED`, `ALERTING`, `ACKNOWLEDGED`, `SNOOZED`, `RESOLVED`, `DISMISSED`, `EXPIRED`
- **`source`**: `CHROME_EXTENSION`, `ANDROID_SIMULATOR`, `FCM_PUSH`

## 4. Validation & Security Rules
- `confidenceScore` must be in `[0, 100]`.
- `userId` must match the authenticated Firebase UID (`request.auth.uid == userId`).
- Status transitions are validated: `RESOLVED` / `DISMISSED` are terminal for active alerting; `ACKNOWLEDGED` stops repetition without marking the underlying discussion `RESOLVED`.
- `captionContext` is optional and omitted if the user disables context retention.
