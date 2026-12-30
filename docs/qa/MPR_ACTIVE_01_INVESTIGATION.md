# `MPR-ACTIVE-01` — Read-Only Investigation Report

> **Status:** **FIXED & VERIFIED ON `TECNO LD7` (Android 10, API 29)**  
> **Date:** 2026-12-23  
> **Fix Applied:**
> - `Daos.kt`: `clearActive(userId, now = ...)`, `markActive()`, and `setEnabled()` now increment `syncRevision = syncRevision + 1` (no Room migration needed).
> - `RepositoryImpls.kt`: Added `buildProfilePayload()` including `"syncRevision"` in `PendingSyncEntity` JSON for both `setActiveProfile()` and `setProfileEnabled()`.
> - `DashboardScreen.kt`: `ActiveProfileHeroCard` renders amber **`Profile paused`** pill when `activeProfile != null && !activeProfile.isEnabled` (preserving `isActive` selection; `observeActive()` unchanged).
> - `SimulatorScreen.kt`: Blocks simulation when `activeProfile == null` or `!activeProfile.isEnabled` with clear snackbar explanation.
> **Verification Evidence:**
> - Unit tests (`testStagingDebugUnitTest`): **11 suites, 60/60 passed** (including 4 new tests in `ProfileEligibilityAndSyncTest`).
> - Lint (`lintStagingDebug`): **0 errors**.
> - Physical screenshot: `docs/ui-ux/audit_screenshots/mpr_active_paused.png` shows amber **`Profile paused`** pill for `sssdd`.
> - Physical Simulator check on `TECNO LD7`: displayed `"Monitoring is paused for 'sssdd'. Enable the profile to simulate alerts."` (0 events created). `sssdd` restored to enabled afterward.

---

## 1. End-to-End Trace (Exact File & Line References)

### A. Enable Switch Path
1. **UI:** `MeetingProfilesScreen.kt:415` → `Switch(checked = profile.isEnabled, onCheckedChange = onToggleEnabled)`
2. **ViewModel:** `MeetingProfilesScreen.kt:144` → `repository.setProfileEnabled(profile.profileId, enabled)`
3. **Repository:** `RepositoryImpls.kt:523–541` (`MeetingProfileRepositoryImpl.setProfileEnabled`) → calls `profileDao.setEnabled(profileId, enabled, now)` and enqueues `MEETING_PROFILE` `UPSERT`.
4. **DAO:** `Daos.kt:78–79`:
   ```sql
   UPDATE meeting_profiles SET isEnabled = :enabled, updatedAtEpochMs = :now WHERE profileId = :profileId
   ```
   *(Does **not** clear `isActive`.)*

### B. Activation Path (Asymmetric Coupling)
- `Daos.kt:69–76` (`MeetingProfileDao.setActiveProfile`): calls `clearActive(userId)` (`isActive = 0`), then `markActive(profileId, now)` which sets **`isActive = 1, isEnabled = 1`**.
- `Daos.kt:57` (`softDeleteById`): sets `isDeleted = 1, isActive = 0, isEnabled = 0`.

### C. Dashboard Active Profile Read Path
1. **DAO:** `Daos.kt:42–43` (`observeActive`):
   ```sql
   SELECT * FROM meeting_profiles WHERE userId = :userId AND isActive = 1 AND isDeleted = 0 LIMIT 1
   ```
   *(Does **not** filter on `isEnabled`.)*
2. **Repository:** `RepositoryImpls.kt:389–390` (`observeActiveProfile`) → maps directly to domain.
3. **ViewModel:** `DashboardScreen.kt:135–139` → passes `activeProfile` directly into `DashboardUiState`.
4. **UI:** `DashboardScreen.kt:432–440` (`ActiveProfileHeroCard`) → **never checks `activeProfile.isEnabled`**, rendering the same active card & status pill (`"Desktop offline"`) whether `isEnabled` is `true` or `false`.

### D. Related Consumers Found
- **`SimulatorScreen.kt:116`:** `observeActiveProfile(user.userId).first()` does **not** check `isEnabled`, so a disabled active profile would still be treated as eligible by the debug Event Simulator.
- **`DetectionEngine.kt:272`:** filters keywords on `it.isEnabled && it.value.isNotBlank()`, assuming the caller already verified profile eligibility.
- **`MPR-SYNC-01` (Bonus Bug Found):** Neither `MeetingProfileDao.setActiveProfile()` (`Daos.kt:66–76`) nor `MeetingProfileDao.setEnabled()` (`Daos.kt:78–79`) increments `syncRevision`, and `RepositoryImpls.kt:501–541` omits `"syncRevision"` from the `PendingSyncEntity` JSON payload (unlike `saveProfile()` and `KeywordDao.setEnabled()`). In multi-device sync, a stale remote document with a higher revision could overwrite an activate/enable toggle.

---

## 2. Existing vs. Expected Behavior

| Profile State | Existing Dashboard Behavior | Expected Behavior (Recommended) |
|---|---|---|
| `isActive = true, isEnabled = true` | Shows active profile + monitoring pill | Show active profile + actual monitoring status |
| `isActive = true, isEnabled = false` | **Identical to enabled** (misleading) | Show selected profile with **`Profile paused`** / **`Disabled`** pill and quick **`Enable`** action (never claim active monitoring) |
| `isActive = false` (any `isEnabled`) | Not shown; shows `"No active profile yet"` when none active | Not shown; shows `"No active profile yet / Set Up Profile"` |

---

## 3. Recommended Business Rule (Preserve `isActive` vs `isEnabled` Separation)
- **`isActive`** = which profile is currently **selected** (at most 1 per user).
- **`isEnabled`** = whether that profile is **enabled for monitoring** (pausable without losing selection).
- **Do NOT filter `observeActive()` on `isEnabled`** — filtering would hide a user's selected profile whenever they pause it, and silently erase their selection from Dashboard.
- Instead:
  1. Keep `observeActive()` returning the selected non-deleted profile.
  2. Update `DashboardScreen.ActiveProfileHeroCard` to explicitly render `Profile paused` state when `!activeProfile.isEnabled` (with a quick action to manage/re-enable).
  3. Update `SimulatorScreen` (and future extension detection contract) to check `activeProfile?.isEnabled == true` before matching.
  4. **Fix companion `MPR-SYNC-01`:** Increment `syncRevision = syncRevision + 1` in `clearActive()`, `markActive()`, and `setEnabled()`, and include `"syncRevision"` in the queued `PendingSyncEntity` JSON.
  5. *(Optional UX note)* Add a clear `"Deactivate"` / `"Clear Active"` button in `MeetingProfilesScreen` (Stage D) if users should also be able to have zero selected profiles without deleting one.

---

## 4. Proposed Implementation & Regression Test Plan (Awaiting Approval)
- **Files (minimal):** `Daos.kt`, `RepositoryImpls.kt`, `DashboardScreen.kt`, `SimulatorScreen.kt`.
- **No Room schema migration required** (existing columns `isActive`, `isEnabled`, `syncRevision` already exist in v3).
- **Tests to add:**
  - `Active + disabled` renders `"Profile paused"` on Dashboard (unit/UI check).
  - `setProfileEnabled()` and `setActiveProfile()` increment `syncRevision` and include it in `PendingSyncEntity` payload.
  - `SimulatorScreen` skips matching when `isEnabled == false`.
  - Physical check on `TECNO LD7`: toggle `sssdd` OFF → verify Dashboard shows **`Profile paused`**; toggle ON → restored; verify `No active profile yet` via disposable profile.
