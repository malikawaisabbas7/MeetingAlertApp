# Database Schema — Meeting Alert

## 1. Local Persistence (Room Database)
Database name: `meeting_alert.db`, Schema export enabled (`exportSchema = true`) for explicit migrations.

### Entities
1. **`user_profiles` (`UserProfileEntity`)**
   - `userId` (PK), `fullName`, `preferredName`, `aliasesJson`, `rollNumber`, `employeeId`, `email`, `updatedAt`
2. **`meeting_profiles` (`MeetingProfileEntity`)**
   - `profileId` (PK), `userId` (FK -> `user_profiles`, indexed), `name`, `description`, `meetingTopic`, `participantName`, `aliasesJson`, `identifier`, `expectedContribution`, `defaultPriority`, `isEnabled`, `isActive`, `createdAt`, `updatedAt`
3. **`keywords` (`KeywordEntity`)**
   - `keywordId` (PK), `profileId` (FK -> `meeting_profiles`, `CASCADE`, indexed), `value`, `category`, `matchingMode`, `priority`, `isEnabled`, `createdAt`
4. **`meeting_sessions` (`MeetingSessionEntity`)**
   - `sessionId` (PK), `userId`, `profileId` (indexed), `profileName`, `meetingTitle`, `platform`, `startedAt`, `endedAt`, `monitoringHealth`, `mentionCount`, `acknowledgedCount`, `resolvedCount`
5. **`mention_events` (`MentionEventEntity`)**
   - `eventId` (PK), `userId`, `sessionId` (FK -> `meeting_sessions`, `CASCADE`, indexed), `profileId` (indexed), `platform`, `matchedKeyword`, `category`, `priority`, `confidenceScore`, `captionContext`, `detectedAt`, `status`, `acknowledgedAt`, `resolvedAt`, `snoozedUntil`, `repetitionCount`, `source`, `schemaVersion`
6. **`alert_settings` (`AlertSettingsEntity`)**
   - `userId` (PK), `soundEnabled`, `vibrationEnabled`, `repeatIntervalSeconds`, `maxRepetitions`, `escalationEnabled`, `quietHoursEnabled`, `quietHoursStartMinutes`, `quietHoursEndMinutes`, `updatedAt`
7. **`pending_sync` (`PendingSyncEntity`)**
   - `syncId` (PK, autoGenerate), `entityType`, `entityId`, `operation` (`UPSERT`, `DELETE`), `payloadJson`, `retryCount`, `lastAttemptAt`, `createdAt`

## 2. DataStore Preferences (`user_preferences.preferences_pb`)
- `theme_mode`: `SYSTEM` | `LIGHT` | `DARK`
- `onboarding_completed`: `Boolean`
- `dev_local_user_id`: `String?` (only used when Firebase is unconfigured in debug builds)
- `last_sync_timestamp`: `Long`

## 3. Cloud Firestore Logical Structure
- `users/{userId}`
- `users/{userId}/meetingProfiles/{profileId}`
- `users/{userId}/meetingProfiles/{profileId}/keywords/{keywordId}`
- `users/{userId}/devices/{deviceId}`
- `users/{userId}/meetingSessions/{sessionId}`
- `users/{userId}/mentionEvents/{eventId}`
- `users/{userId}/alertSettings/default`
