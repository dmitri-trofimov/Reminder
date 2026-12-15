# Reminder — Product Specification

## 1. Overview & Architecture

Reminder is a backend-free, offline-first personal reminder app for **Android Phone** and **Wear OS** (`applicationId = "me.dmitritrofimov.reminder"` on both devices). It provides three escalating alert levels, synchronized phone-and-watch ringing/dismissal (Samsung Clock style), recurrence, snooze, and a local Android IPC API so companion apps such as **Sky Personal Assistant** can perform full reminder CRUD from either Phone or Watch.

- **UI Language:** English (`res/values/strings.xml` only; zero hardcoded UI copy so additional locales can be added cleanly).
- **Visual System:** Material 3 with Dynamic Color on Android 12+ (curated M3 light/dark fallback) on Phone, and Wear Compose Material 3 on Watch.

## 2. Reminder Data & Lifecycle

Each reminder stores:
- `id` (UUID), `title` (required, non-blank), `notes` (optional).
- `triggerAtEpochMillis` (scheduled firing instant), `snoozedUntilEpochMillis` (optional temporary snooze override that preserves the underlying recurrence anchor), `snoozeDurationMinutes` (`1..120`, default `10`).
- `level`: `GENTLE` (tier 1), `ALARM` (tier 2), or `CRITICAL` (tier 3).
- `recurrence`: `NONE`, `DAILY`, `WEEKLY` (ISO weekdays `1..7`), `MONTHLY` (clamped anchor day so Jan 31 -> Feb 28 -> Mar 31 never drifts), or `YEARLY` (leap-day safe).
- `enabled`, `lastFiredAtEpochMillis` (idempotency guard against duplicate firing), `updatedAtEpochMillis`, and `deleted` (30-day tombstone for conflict-free sync).

Lifecycle rules:
- **Dismissing** a `NONE` reminder disables it (`enabled = false`); dismissing a recurring reminder clears any snooze and advances `triggerAtEpochMillis` to the next wall-clock occurrence strictly after the dismissal/firing time (preserving local time across DST transitions).
- **Snoozing** sets `snoozedUntilEpochMillis = now + snoozeDurationMinutes` while keeping `triggerAtEpochMillis` intact.
- **Re-enabling** a paused reminder whose timestamp is in the past rolls it forward to the next future occurrence (or the next matching wall-clock time for one-shot reminders).

## 3. Three Alert Levels

1. **Level 1 — Notification (`GENTLE`):**
   - Scheduled via `AlarmManager.setExactAndAllowWhileIdle()`.
   - Posts a local notification on each device respecting system sound and Do Not Disturb, with **Done** and **Snooze** actions.
2. **Level 2 — Alarm (`ALARM`):**
   - Scheduled via `AlarmManager.setAlarmClock()`.
   - Launches a foreground `mediaPlayback` service and full-screen lockscreen-ready UI (`FullScreenIntent`, `showWhenLocked`, `turnScreenOn`). Phone plays the system alarm ringtone (with synthesized chime fallback) on `USAGE_ALARM` plus rhythmic vibration; Watch uses rhythmic vibration only (no speaker audio, avoiding double-ringing echo with Phone).
   - Both Phone and Watch foreground the **reminder message** (large Title + Notes) rather than a giant clock, omit level badges/elapsed timers/recurrence pills, and use the reminder's configured `snoozeDurationMinutes` directly (no snooze duration picker on the ringing screen).
   - On Phone, follows the Google/Samsung Clock presentation pattern: launches full-screen automatically when locked/screen off (and for in-app tests), shows a compact heads-up notification with **Dismiss** / **Snooze** when unlocked in another app (tapping opens full-screen and immediately clears the heads-up banner onto a silent ongoing shade notification). The full-screen UI shows a quiet scheduled time (or `Snoozed from HH:MM` chip when re-firing from snooze), oversized left-aligned **Title**, readable **Notes** with a left accent bar, and a chunky captionless single-pill **Dual-Drag** slider (`84dp` tall full-pill track with `28dp` horizontal margins, positioned `128dp` above the navigation bar to match the Android incoming-call thumb zone; slide left to **Snooze**, slide right to **Done**, or single-tap either side anchor) enclosing an inset `88×72dp` horizontal capsule puck (`6dp` concentric gap).
   - On Watch, clears any heads-up banner onto the silent ongoing channel as soon as the ringing screen opens, and shows plain unboxed current time at the top (plus `Snoozed from HH:MM` if snoozed), centered Hero **Title** + optional note preview, and two Samsung-style floating circular pull-out buttons at the bottom (**Snooze** left, **Done** right) with breathing halos and zero side rim arcs. Pulling either orb out of its ring in any direction dims the text and triggers on release; a short tap nudges the orb with a brief drag hint.
3. **Level 3 — Critical Alarm (`CRITICAL`):**
   - Everything from Level 2 (including the standard system alarm ringtone with synthesized chime fallback), plus notification channel DND bypass (`setBypassDnd(true)`), temporary `STREAM_ALARM` boost to maximum volume (previous volume is saved once and **always restored** on dismiss, snooze, auto-timeout, or service destruction), and stronger alarm vibration.
   - On Watch, plays strong vibration only when the paired phone is connected nearby over Bluetooth (preventing echo), and automatically falls back to playing alarm audio at boosted volume on the watch when the phone is disconnected.
   - Both Phone and Watch use a crimson-tinted dark palette with a pulsing crimson screen-edge perimeter (no redundant `CRITICAL` or `DND bypassed` badges), immediately replacing any high-priority heads-up notification with the silent ongoing shade entry as soon as the full-screen UI opens (and skipping the heads-up banner completely for in-app tests).
   - Uses **asymmetric accidental-dismissal protection** while keeping audio/vibration active until confirmed:
     - **Snooze** stays fast and immediate (slide left on Phone with anchor single-tap disabled; standard omni-directional pull-out on Watch).
     - **Done** requires holding past the pull/slide threshold for **1.2 seconds** with an unoccluded reverse countdown: on Phone, sliding to the right rail edge drains a full-rail countdown bar while displaying the remaining seconds inside the capsule puck; on Watch, pulling **Done** outside its ring in any direction drains a **60-tick** countdown ring around the entire outer watch edge. Releasing early snaps the handle back; completing the 1.2s countdown triggers a subtle haptic confirmation and a green ready state so lifting the finger finishes **Done**.
4. **Safety Auto-Timeout:**
   - Unattended Level 2/3 alarms automatically silence after **10 minutes**, restore alarm volume, dismiss/advance the instance, and post a **Missed reminder** notification.

## 4. Phone <-> Watch Synchronization

- **State Sync (`DataClient` at `/reminder/snapshot`):**
  - Every local mutation persists atomically and pushes the snapshot via urgent `DataItem`.
  - Incoming snapshots merge using **Last-Write-Wins** on `updatedAtEpochMillis` (delete tombstones win on ties).
  - Both Phone and Watch independently schedule their own `AlarmManager` alarms so both fire simultaneously at the scheduled second, even if Bluetooth is temporarily disconnected.
- **Real-Time Alert Sync (`MessageClient` at `/reminder/ring_event`):**
  - Firing sends `START` (`instanceId = "$reminderId:$fireAt"`).
  - Dismissing or snoozing on either device immediately stops local audio/vibration and sends `DISMISS` or `SNOOZE` (with exact `snoozedUntilEpochMillis`) to the peer, silencing it and keeping both devices synchronized. Recently settled `instanceId` values are tracked in memory to prevent late peer `START` pings from re-triggering.
- **Watch Capabilities:** View upcoming & paused reminders, inspect details, toggle enable/disable, delete with confirmation, request sync, and dismiss/snooze ringing alerts. Editing stays on Phone.

## 5. Permissions & Setup UX

- The Phone main screen shows a live **Setup Checklist Card** (re-checked on `ON_RESUME`) for missing core permissions (**Notifications**, **Alarms & reminders**, **Full-screen alarms**) plus optional hardening (**Do Not Disturb override** for Level 3, **Unrestricted battery**). Once core permissions are granted, the card auto-hides; the full permission panel remains accessible from the top bar at any time.
- Built-in **Test alert levels** (bell icon) and **Silent screen preview** (eye icon) panels let the user immediately trigger Level 1, Level 2, or Level 3 on both Phone and Watch — either with full live sound/vibration or completely muted for quiet UI testing.

## 6. External App IPC Contract (Sky Integration)

Both Phone and Watch expose an exported `ContentProvider` protected by `signature` permission `me.dmitritrofimov.reminder.permission.MANAGE_REMINDERS`:

- **Authority / URI:** `content://me.dmitritrofimov.reminder.provider`
- **Invocation:** `ContentResolver.call(uri, method, argJson, null)`
- **Response `Bundle`:**
  - `protocol_version: Int` (`1`)
  - `ok: Boolean`
  - `data_json: String?` (when `ok == true`)
  - `error_code: String?` (`UNKNOWN_METHOD`, `INVALID_ARGUMENT`, `NOT_FOUND`, `INTERNAL_ERROR`) & `error_message: String?` (when `ok == false`)
- **Supported Methods:**
  - `ping` -> `{"protocolVersion":1,"app":"me.dmitritrofimov.reminder"}`
  - `list_reminders` (`{"activeOnly":bool?,"level":string?,"fromEpochMillis":long?,"toEpochMillis":long?}`) -> `{"reminders":[ReminderDto...]}`
  - `create_reminder` (`{"title":string,"triggerAtEpochMillis":long?,"triggerAtIso":string?,"level":"GENTLE"|"ALARM"|"CRITICAL"|"1"|"2"|"3"?,"recurrence":RecurrenceRule?,"notes":string?,"snoozeDurationMinutes":int?,"enabled":bool?}`) -> `{"reminder":ReminderDto}`
  - `update_reminder` (`{"id":string, ...partial fields}`) -> `{"reminder":ReminderDto}`
  - `delete_reminder` (`{"id":string}`) -> `{"deleted":true,"id":string}`
