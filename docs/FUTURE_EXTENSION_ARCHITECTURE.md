# Future Chrome Extension Architecture — Meeting Alert

## 1. Overview
Release 2 introduces a **Chrome Manifest V3 Extension** that connects to the same Firebase project and adheres to `EVENT_CONTRACT.md`.

## 2. Platform Adapter Contract (TypeScript Target)
```ts
export interface MeetingPlatformAdapter {
  readonly platform: "GOOGLE_MEET" | "MICROSOFT_TEAMS" | "ZOOM";
  isSupported(url: string): boolean;
  getMeetingStatus(): MeetingStatus;
  startCaptionMonitoring(onCaption: (caption: CaptionChunk) => void): void;
  stopCaptionMonitoring(): void;
}
```
Planned adapters:
- `GoogleMeetAdapter` (Release 2)
- `MicrosoftTeamsAdapter` (Release 4)
- `ZoomAdapter` (Release 4)

## 3. Shared Detection Engine Porting
The Android `domain/detection/` package (`TextNormalizer`, `ExactMatcher`, `FuzzyMatcher`, `ContextClassifier`, `ConfidenceScorer`, `PriorityEvaluator`, `DuplicateEventDetector`) is written as pure, framework-free Kotlin with deterministic rule-based logic so every rule and threshold can be ported 1:1 to TypeScript in the Chrome Extension.

## 4. Cross-Device Flow
1. User activates a `MeetingProfile` on Android (synced to Firestore).
2. Chrome Extension authenticates with the same Firebase user, fetches active profile & keywords.
3. Extension observes live captions, runs detection engine locally in the browser.
4. On match, Extension triggers a Chrome Desktop Notification and writes `MentionEvent` to `users/{userId}/mentionEvents/{eventId}`.
5. Cloud Function / backend triggers FCM push to registered Android devices.
6. Acknowledging on either Desktop or Android updates `status = ACKNOWLEDGED` in Firestore, stopping repetitions on both devices.
