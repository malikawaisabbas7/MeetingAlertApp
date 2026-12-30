# Firestore Data Model — Meeting Alert

> **Scope:** Maps existing Room entities (`Entities.kt`) and domain models (`Models.kt`) to Cloud Firestore collections, document IDs, server timestamps, versioning, and deletion tombstones.

---

## 1. Collection Hierarchy (Strict `userId` Ownership)

```text
users/{userId}                                          (UserProfile + account metadata)
  ├── meetingProfiles/{profileId}                       (MeetingProfile)
  │     └── keywords/{keywordId}                        (Keyword)
  ├── devices/{deviceId}                                (Registered Android / Extension devices)
  ├── alertSettings/default                             (AlertSettings singleton per user)
  ├── meetingSessions/{sessionId}                       (MeetingSession)
  └── mentionEvents/{eventId}                           (MentionEvent)
        └── deliveries/{deliveryId}                     (Server-written FCM delivery audit)
```

---

## 2. Document Schemas & Room vs. Firestore Differences

All Firestore documents include synchronization metadata fields not currently stored in Room:
- `schemaVersion: Int` (currently `1`)
- `updatedAtEpochMs: Long` (client logical timestamp for LWW comparison)
- `serverUpdatedAt: Timestamp` (`FieldValue.serverTimestamp()` — authoritative server ordering)
- `updatedByDeviceId: String` (prevents echo loops and aids conflict debugging)
- `isDeleted: Boolean` + `deletedAtEpochMs: Long?` (soft-delete tombstone for reliable multi-device deletion sync; hard-purged later by retention)

### 2.1 `users/{userId}`
- **Room:** `UserProfileEntity` (`user_profiles`)
- **Fields:** `userId`, `fullName`, `preferredName`, `aliases: List<String>`, `rollNumber`, `employeeId`, `email`, `updatedAtEpochMs`, `serverUpdatedAt`, `updatedByDeviceId`, `schemaVersion`.
- **Difference from Room:** Firestore root user document also acts as the parent namespace for all user subcollections.

### 2.2 `users/{userId}/meetingProfiles/{profileId}`
- **Room:** `MeetingProfileEntity` (`meeting_profiles`)
- **Fields:** `profileId`, `userId`, `name`, `description`, `meetingTopic`, `participantName`, `aliases: List<String>`, `identifier`, `expectedContribution`, `defaultPriority`, `isEnabled`, `isActive`, `createdAtEpochMs`, `updatedAtEpochMs`, `serverUpdatedAt`, `updatedByDeviceId`, `isDeleted`, `deletedAtEpochMs`, `schemaVersion`.
- **Difference from Room:** `isActive` is synced, but when another device activates a profile, inbound sync must atomically clear local `isActive` on other profiles via `MeetingProfileDao.setActiveProfile()`.

### 2.3 `users/{userId}/meetingProfiles/{profileId}/keywords/{keywordId}`
- **Room:** `KeywordEntity` (`keywords`)
- **Fields:** `keywordId`, `profileId`, `userId` *(add for rules/collectionGroup)*, `value`, `category`, `matchingMode`, `priority`, `isEnabled`, `createdAtEpochMs`, `updatedAtEpochMs` *(add to Room/Domain)*, `serverUpdatedAt`, `updatedByDeviceId`, `isDeleted`, `deletedAtEpochMs`, `schemaVersion`.
- **Difference from Room:** `KeywordEntity` currently lacks `updatedAtEpochMs` and `userId`; adding `updatedAtEpochMs` (Room v1→v2 migration) enables LWW conflict resolution on keyword edits/toggles.

### 2.4 `users/{userId}/devices/{deviceId}`
- **Room:** *(Currently no `DeviceEntity` in Room; `DeviceRepositoryImpl` only returns a hardcoded current device.)*
- **Proposed Room Addition (`DeviceEntity` in Room v2):** Cache `users/{userId}/devices` locally so Settings → Connected Devices works offline and displays desktop Chrome Extension devices alongside Android devices.
- **Fields:** `deviceId`, `userId`, `deviceName`, `deviceType` (`ANDROID` | `CHROME_EXTENSION`), `fcmToken: String?`, `tokenUpdatedAtEpochMs: Long?`, `appVersion: String`, `lastActiveEpochMs`, `isActiveSession: Boolean`, `serverUpdatedAt`.

### 2.5 `users/{userId}/alertSettings/default`
- **Room:** `AlertSettingsEntity` (`alert_settings`)
- **Fields:** `userId`, `soundEnabled`, `vibrationEnabled`, `repeatIntervalSeconds`, `maxRepetitions`, `escalationEnabled`, `quietHoursEnabled`, `quietHoursStartMinutes`, `quietHoursEndMinutes`, `retainCaptionContext`, `dataRetentionDays`, `updatedAtEpochMs`, `serverUpdatedAt`, `updatedByDeviceId`, `schemaVersion`.

### 2.6 `users/{userId}/meetingSessions/{sessionId}`
- **Room:** `MeetingSessionEntity` (`meeting_sessions`)
- **Fields:** `sessionId`, `userId`, `profileId`, `profileName`, `meetingTitle`, `platform`, `startedAtEpochMs`, `endedAtEpochMs`, `monitoringHealth`, `mentionCount`, `acknowledgedCount`, `resolvedCount`, `updatedAtEpochMs` *(add in Room v2)*, `serverUpdatedAt`, `isDeleted`, `schemaVersion`.

### 2.7 `users/{userId}/mentionEvents/{eventId}`
- **Room:** `MentionEventEntity` (`mention_events`)
- **Fields:** Matches `EVENT_CONTRACT.md` + `MentionEvent.toFirestoreMap()`:
  `schemaVersion`, `eventId`, `userId`, `sessionId`, `profileId`, `platform`, `matchedKeyword`, `category`, `priority`, `confidenceScore` (`0..100`), `captionContext`, `detectedAtEpochMs`, `status`, `acknowledgedAtEpochMs`, `resolvedAtEpochMs`, `snoozedUntilEpochMs`, `repetitionCount`, `source` (`ANDROID_SIMULATOR` | `CHROME_EXTENSION` | `FCM_PUSH`), `updatedAtEpochMs`, `serverUpdatedAt`, `updatedByDeviceId`, `isDeleted`.

### 2.8 `users/{userId}/mentionEvents/{eventId}/deliveries/{deliveryId}`
- **Room:** Not stored locally (server-only audit log).
- **Fields:** `deliveryId`, `deviceId`, `status` (`SENT` | `FAILED` | `INVALID_TOKEN`), `errorCode`, `sentAt` (`serverTimestamp`).

---

## 3. Room Schema Migration Plan (v1 → v2)

When implementing Phase 2/3, add a proper `Migration(1, 2)` (never `fallbackToDestructiveMigration` in production):
1. Add `devices` table (`DeviceEntity`).
2. Add `updatedAtEpochMs`, `syncStatus` (`SYNCED` | `PENDING` | `FAILED`), `isDeleted` columns as needed to `keywords`, `meeting_sessions`, `mention_events`.
3. Export schema `2.json` via KSP (`room.schemaLocation`) and cover `1 → 2` with `MigrationTestHelper`.
