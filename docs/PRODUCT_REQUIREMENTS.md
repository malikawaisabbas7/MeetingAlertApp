# Product Requirements Document (PRD) — Meeting Alert

## 1. Product Vision
**Meeting Alert** is a cross-platform intelligent meeting companion designed for students, engineers, and professionals who attend long online meetings where they only need to contribute during specific moments. Instead of forcing continuous attention for hours, Meeting Alert monitors configured identifiers, topics, and keywords (via a future desktop Chrome Extension) and delivers smart, escalating alerts to both desktop and Android.

## 2. Target Users
- **University Students:** Waiting for their name, roll number, or presentation topic during long lectures or viva sessions.
- **Software Engineers / Leads:** Waiting for their assigned task, module, or name in sprint/architecture meetings.
- **Project Managers / Consultants:** Monitoring client or stakeholder calls for specific deliverables or action items.

## 3. Core Problem & Solution
- **Problem:** Missing a direct question or mention in a 1–2 hour meeting causes professional or academic issues; staying hyper-focused wastes productive time.
- **Solution:** User-configured **Meeting Profiles** + **Keywords/Identifiers** + **Smart Alarm Lifecycle** (`DETECTED` -> `ALERTING` -> `ACKNOWLEDGED` / `SNOOZED` -> `RESOLVED` / `DISMISSED`). Alerts repeat until acknowledged and stop immediately upon acknowledgement.

## 4. Phased Delivery Strategy
### Phase 1 — Native Android Application (Current MVP)
- Onboarding & honest capability disclosure (no live desktop captioning on Android).
- Authentication (Firebase Auth + dev-only local fallback when `google-services.json` is absent).
- User Profile & Identifiers (full name, preferred name, aliases, roll number, employee ID).
- Meeting Profiles (create, edit, duplicate, activate/deactivate, delete).
- Keyword Management (categories, matching modes: Exact, Case-Insensitive, Fuzzy, Phrase; priority levels).
- Home Dashboard (honest monitoring status, today's alerts, unacknowledged count, recent sessions, dev simulator shortcut).
- Alert Management & Smart Alarm System (repeat intervals, max repetitions, escalation, quiet hours, notification actions).
- Meeting History & Filtering.
- Notification & App Settings (light/dark/system theme, data retention, privacy controls, account deletion).
- Development-only Event Simulator (debug builds only) to validate end-to-end detection, notification, and persistence flows.

### Phase 2 — Chrome Extension (Future)
- Manifest V3 extension for Google Meet (later Teams, Zoom) observing live captions, running the shared detection engine, triggering desktop alerts, and syncing qualifying `MentionEvent` records to Firebase -> FCM -> Android.

## 5. Non-Goals for Android MVP
- No on-device Google Meet caption scraping.
- No microphone/audio recording or speech-to-text processing.
- No unrelated permissions (contacts, call logs, background location).
