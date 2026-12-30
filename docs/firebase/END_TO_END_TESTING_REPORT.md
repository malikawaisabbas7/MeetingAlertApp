# End-to-End Testing Report — Meeting Alert (Stage 6)

> Results are strictly separated by execution environment.

- **Android JVM Unit Tests (`.\gradlew.bat testDebugUnitTest`):** Covers domain detection, alert lifecycle, ViewModel regression, `SessionLifecycleCoordinator`, `OutboundSyncHardeningTest`, `InboundSyncAndConflictTest`, and `AccountDeletionIntegrationTest` (mocked Firebase SDKs).
- **Android Instrumentation Tests (`connectedDebugAndroidTest`):** Verified Room v1 → v2 → v3 migration (`MIGRATION_1_2` + `MIGRATION_2_3`), foreign-key `@Upsert` preservation, and `DeviceEntity` on `TECNO_LD7`.
- **Cloud Functions Unit & Emulator Tests (`functions/test/`):**
  - `validation.test.ts`: Event validation, status transition eligibility, and delivery ID determinism.
  - `delivery_emulator.test.ts`: Real Firestore Emulator + mockable `MessagingAdapter` testing `SENT`, `FAILED → SENT` recovery, expired `SENDING` lease recovery, duplicate skip, and invalid token cleanup across multi-device fan-out.
  - `firestore.rules.test.ts`: Real Firestore Emulator security rules verification (cross-user isolation, immutable `userId`, invalid status/score rejection, client `users/{uid}` delete & `deliveries` write denial).
- **Live Multi-Device Two-Phone Staging:** Not executed in this single-device (`TECNO_LD7`) + un-deployed local environment.

