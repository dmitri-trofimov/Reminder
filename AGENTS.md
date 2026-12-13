# AGENTS.md — Reminder (Android Phone + Wear OS)

## Build & Verification Commands

Run from `d:\Personal\Reminder`:

- Full verification (unit tests + lint + both debug APKs):
  ```powershell
  .\gradlew.bat testDebugUnitTest :app:lintDebug :wear:lintDebug :app:assembleDebug :wear:assembleDebug
  ```
- Fast unit tests only:
  ```powershell
  .\gradlew.bat :shared:testDebugUnitTest :app:testDebugUnitTest :wear:testDebugUnitTest
  ```

## Non-Negotiable Invariants

1. **Identical Application ID:** `:app` and `:wear` MUST both use `applicationId = "me.dmitritrofimov.reminder"` so Wearable Data Layer (`DataClient` + `MessageClient`) can sync between phone and watch.
2. **Backend-Free & Offline-First:** Every reminder is stored locally and scheduled independently on both Phone and Watch so alarms fire on time even when Bluetooth/network is unavailable.
3. **Tombstone LWW Sync:** Deletions MUST persist a `deleted = true` tombstone with `updatedAtEpochMillis` so deleting from Watch or Phone never resurrects stale items during Data Layer merges.
4. **Volume Restoration for Critical Level:** Any temporary `STREAM_ALARM` volume boost for Level 3 (`CRITICAL`) MUST save the previous volume and reliably restore it on dismiss, snooze, auto-timeout, or service destruction.
5. **Localization Hygiene:** Never hardcode user-visible UI strings in Kotlin/Compose — keep all copy in `res/values/strings.xml` so additional locales can be added cleanly.
6. **Stable External IPC Contract:** Do not break `content://me.dmitritrofimov.reminder.provider` methods (`list_reminders`, `create_reminder`, `update_reminder`, `delete_reminder`) or JSON field names without updating `SPEC.md` and Sky Personal Assistant.

## Agent Verification Checklist

- Confirm `SPEC.md` matches all user-facing behaviors, permission flows, recurrence rules, and IPC JSON schemas.
- Check alarm rescheduling on boot (`BOOT_COMPLETED`, `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED`) and after Data Layer sync merges.
- Check concurrency and idempotency of simultaneous Phone+Watch firing, dismiss, and snooze (`instanceId` matching so a peer dismiss never kills a newer alarm).
- Confirm unit tests inject `Clock`/`ZoneId` deterministically (no `Thread.sleep` or system-time flakiness).
