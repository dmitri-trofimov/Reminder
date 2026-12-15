package me.dmitritrofimov.reminder.shared.repository

import java.time.Clock
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.dmitritrofimov.reminder.shared.domain.RecurrenceCalculator
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.shared.storage.ReminderStore

class ReminderRepository(
    private val store: ReminderStore,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val onLocalMutation: suspend (List<Reminder>) -> Unit = {},
) {
    private val mutex = Mutex()
    private var initialized = false
    private val rawById = LinkedHashMap<String, Reminder>()

    private val _visibleReminders = MutableStateFlow<List<Reminder>>(emptyList())
    val visibleReminders: StateFlow<List<Reminder>> = _visibleReminders.asStateFlow()

    suspend fun initialize() {
        mutex.withLock {
            ensureLoadedLocked()
        }
    }

    suspend fun getAllIncludingDeleted(): List<Reminder> = mutex.withLock {
        ensureLoadedLocked()
        rawById.values.toList()
    }

    suspend fun list(
        activeOnly: Boolean = false,
        level: ReminderLevel? = null,
        fromEpochMillis: Long? = null,
        toEpochMillis: Long? = null,
    ): List<Reminder> = mutex.withLock {
        ensureLoadedLocked()
        sortVisible(
            rawById.values.filter { r ->
                if (r.deleted) return@filter false
                if (activeOnly && !r.enabled) return@filter false
                if (level != null && r.level != level) return@filter false
                val effective = r.snoozedUntilEpochMillis ?: r.triggerAtEpochMillis
                if (fromEpochMillis != null && effective < fromEpochMillis) return@filter false
                if (toEpochMillis != null && effective > toEpochMillis) return@filter false
                true
            },
        )
    }

    suspend fun getById(id: String): Reminder? = mutex.withLock {
        ensureLoadedLocked()
        rawById[id]?.takeUnless { it.deleted }
    }

    suspend fun create(
        title: String,
        triggerAtEpochMillis: Long,
        level: ReminderLevel = ReminderLevel.URGENT,
        recurrence: RecurrenceRule = RecurrenceRule(),
        notes: String = "",
        snoozeDurationMinutes: Int = Reminder.DEFAULT_SNOOZE_MINUTES,
        enabled: Boolean = true,
        id: String? = null,
    ): Reminder {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "Title must not be blank" }
        val now = clock.millis()
        val zone = zoneIdProvider()
        val normalizedRecurrence = RecurrenceCalculator.withAnchorDay(recurrence, triggerAtEpochMillis, zone)
        val reminder = Reminder(
            id = id?.trim()?.takeIf { it.isNotEmpty() } ?: idGenerator(),
            title = cleanTitle,
            notes = notes.trim(),
            triggerAtEpochMillis = triggerAtEpochMillis,
            level = level,
            recurrence = normalizedRecurrence,
            enabled = enabled,
            snoozedUntilEpochMillis = null,
            snoozeDurationMinutes = snoozeDurationMinutes.coerceIn(
                Reminder.MIN_SNOOZE_MINUTES,
                Reminder.MAX_SNOOZE_MINUTES,
            ),
            lastFiredAtEpochMillis = null,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now,
            deleted = false,
        )
        val snapshot = mutex.withLock {
            ensureLoadedLocked()
            rawById[reminder.id] = reminder
            persistAndPublishLocked(now)
        }
        onLocalMutation(snapshot)
        return reminder
    }

    suspend fun update(
        id: String,
        title: String? = null,
        notes: String? = null,
        triggerAtEpochMillis: Long? = null,
        level: ReminderLevel? = null,
        recurrence: RecurrenceRule? = null,
        enabled: Boolean? = null,
        snoozeDurationMinutes: Int? = null,
        clearSnooze: Boolean = false,
    ): Reminder? {
        val now = clock.millis()
        val zone = zoneIdProvider()
        val result: Pair<Reminder, List<Reminder>> = mutex.withLock {
            ensureLoadedLocked()
            val existing = rawById[id]?.takeUnless { it.deleted } ?: return null
            val newTitle = title?.trim() ?: existing.title
            require(newTitle.isNotEmpty()) { "Title must not be blank" }

            val targetTrigger = triggerAtEpochMillis ?: existing.triggerAtEpochMillis
            val targetRecurrence = RecurrenceCalculator.withAnchorDay(
                recurrence ?: existing.recurrence,
                targetTrigger,
                zone,
            )
            val triggerChanged = triggerAtEpochMillis != null && triggerAtEpochMillis != existing.triggerAtEpochMillis
            val targetEnabled = enabled ?: existing.enabled
            val reEnabling = enabled == true && !existing.enabled

            val resolvedTrigger = if (reEnabling && triggerAtEpochMillis == null) {
                RecurrenceCalculator.rollForwardIfPast(targetTrigger, targetRecurrence, now, zone)
            } else {
                targetTrigger
            }

            val updated = existing.copy(
                title = newTitle,
                notes = notes?.trim() ?: existing.notes,
                triggerAtEpochMillis = resolvedTrigger,
                level = level ?: existing.level,
                recurrence = targetRecurrence,
                enabled = targetEnabled,
                snoozedUntilEpochMillis = when {
                    clearSnooze || triggerChanged || !targetEnabled -> null
                    else -> existing.snoozedUntilEpochMillis
                },
                snoozeDurationMinutes = (snoozeDurationMinutes ?: existing.snoozeDurationMinutes).coerceIn(
                    Reminder.MIN_SNOOZE_MINUTES,
                    Reminder.MAX_SNOOZE_MINUTES,
                ),
                lastFiredAtEpochMillis = if (triggerChanged || reEnabling) null else existing.lastFiredAtEpochMillis,
                updatedAtEpochMillis = maxOf(now, existing.updatedAtEpochMillis + 1),
            )
            rawById[id] = updated
            updated to persistAndPublishLocked(now)
        }
        onLocalMutation(result.second)
        return result.first
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Reminder? {
        return update(id = id, enabled = enabled, clearSnooze = !enabled)
    }

    suspend fun delete(id: String): Reminder? {
        val now = clock.millis()
        val result: Pair<Reminder, List<Reminder>> = mutex.withLock {
            ensureLoadedLocked()
            val existing = rawById[id]?.takeUnless { it.deleted } ?: return null
            val tombstone = existing.copy(
                enabled = false,
                snoozedUntilEpochMillis = null,
                deleted = true,
                updatedAtEpochMillis = maxOf(now, existing.updatedAtEpochMillis + 1),
            )
            rawById[id] = tombstone
            tombstone to persistAndPublishLocked(now)
        }
        onLocalMutation(result.second)
        return result.first
    }

    /**
     * Restores a previously deleted reminder snapshot (e.g. via Undo) with a strictly newer
     * [Reminder.updatedAtEpochMillis] so LWW sync overrides the deletion tombstone on peer devices.
     */
    suspend fun restore(reminder: Reminder): Reminder {
        val now = clock.millis()
        val result: Pair<Reminder, List<Reminder>> = mutex.withLock {
            ensureLoadedLocked()
            val current = rawById[reminder.id]
            val restored = reminder.copy(
                deleted = false,
                updatedAtEpochMillis = maxOf(
                    now,
                    reminder.updatedAtEpochMillis + 1,
                    (current?.updatedAtEpochMillis ?: 0L) + 1,
                ),
            )
            rawById[restored.id] = restored
            restored to persistAndPublishLocked(now)
        }
        onLocalMutation(result.second)
        return result.first
    }

    /**
     * Marks all currently due pending reminders as fired for their effective trigger instant,
     * preventing duplicate AlarmManager triggers while notifications/alarms are active.
     */
    suspend fun claimDueReminders(graceWindowMillis: Long = 5_000L): List<Reminder> {
        val now = clock.millis()
        val cutoff = now + graceWindowMillis
        val claimed = mutableListOf<Reminder>()
        mutex.withLock {
            ensureLoadedLocked()
            for (r in rawById.values.toList()) {
                val effective = r.effectiveTriggerAtEpochMillis ?: continue
                if (r.lastFiredAtEpochMillis == effective) continue
                if (effective <= cutoff) {
                    val updated = r.copy(lastFiredAtEpochMillis = effective)
                    rawById[r.id] = updated
                    claimed += updated
                }
            }
            if (claimed.isNotEmpty()) {
                persistAndPublishLocked(now)
            }
        }
        return claimed.sortedWith(
            compareByDescending<Reminder> { it.level.tier }.thenBy { it.effectiveTriggerAtEpochMillis ?: Long.MAX_VALUE },
        )
    }

    suspend fun dismiss(id: String, firedAtEpochMillis: Long? = null, notifySync: Boolean = true): Reminder? {
        val now = clock.millis()
        val zone = zoneIdProvider()
        val result: Pair<Reminder, List<Reminder>> = mutex.withLock {
            ensureLoadedLocked()
            val existing = rawById[id]?.takeUnless { it.deleted } ?: return null
            val reference = maxOf(now, firedAtEpochMillis ?: now)
            val updated = if (existing.recurrence.isRecurring) {
                val next = RecurrenceCalculator.nextOccurrenceAfter(
                    currentTriggerMillis = existing.triggerAtEpochMillis,
                    rule = existing.recurrence,
                    referenceMillis = reference,
                    zoneId = zone,
                )
                if (next != null) {
                    existing.copy(
                        triggerAtEpochMillis = next,
                        snoozedUntilEpochMillis = null,
                        lastFiredAtEpochMillis = null,
                        enabled = true,
                        updatedAtEpochMillis = maxOf(now, existing.updatedAtEpochMillis + 1),
                    )
                } else {
                    existing.copy(
                        enabled = false,
                        snoozedUntilEpochMillis = null,
                        updatedAtEpochMillis = maxOf(now, existing.updatedAtEpochMillis + 1),
                    )
                }
            } else {
                existing.copy(
                    enabled = false,
                    snoozedUntilEpochMillis = null,
                    updatedAtEpochMillis = maxOf(now, existing.updatedAtEpochMillis + 1),
                )
            }
            rawById[id] = updated
            updated to persistAndPublishLocked(now)
        }
        if (notifySync) {
            onLocalMutation(result.second)
        }
        return result.first
    }

    suspend fun snooze(
        id: String,
        customMinutes: Int? = null,
        exactSnoozeUntilEpochMillis: Long? = null,
        notifySync: Boolean = true,
    ): Reminder? {
        val now = clock.millis()
        val result: Pair<Reminder, List<Reminder>> = mutex.withLock {
            ensureLoadedLocked()
            val existing = rawById[id]?.takeUnless { it.deleted } ?: return null
            val minutes = (customMinutes ?: existing.snoozeDurationMinutes).coerceIn(
                Reminder.MIN_SNOOZE_MINUTES,
                Reminder.MAX_SNOOZE_MINUTES,
            )
            val targetSnoozeUntil = exactSnoozeUntilEpochMillis ?: (now + minutes * 60_000L)
            val updated = existing.copy(
                enabled = true,
                snoozedUntilEpochMillis = targetSnoozeUntil,
                lastFiredAtEpochMillis = null,
                updatedAtEpochMillis = maxOf(now, existing.updatedAtEpochMillis + 1),
            )
            rawById[id] = updated
            updated to persistAndPublishLocked(now)
        }
        if (notifySync) {
            onLocalMutation(result.second)
        }
        return result.first
    }

    /**
     * Merges a snapshot received from a peer device using Last-Write-Wins on [Reminder.updatedAtEpochMillis].
     * Never triggers [onLocalMutation] to avoid sync echo loops.
     */
    suspend fun mergeRemoteSnapshot(remoteReminders: List<Reminder>): Boolean {
        val now = clock.millis()
        return mutex.withLock {
            ensureLoadedLocked()
            var changed = false
            for (remote in remoteReminders) {
                val local = rawById[remote.id]
                val shouldAccept = when {
                    local == null -> true
                    remote.updatedAtEpochMillis > local.updatedAtEpochMillis -> true
                    remote.updatedAtEpochMillis == local.updatedAtEpochMillis && remote.deleted && !local.deleted -> true
                    else -> false
                }
                if (shouldAccept) {
                    // Preserve local lastFiredAtEpochMillis only if the effective trigger hasn't changed.
                    val preservedFired = if (
                        local != null &&
                        local.effectiveTriggerAtEpochMillis == remote.effectiveTriggerAtEpochMillis
                    ) {
                        local.lastFiredAtEpochMillis
                    } else {
                        null
                    }
                    rawById[remote.id] = remote.copy(lastFiredAtEpochMillis = preservedFired)
                    changed = true
                }
            }
            if (changed) {
                persistAndPublishLocked(now)
            }
            changed
        }
    }

    suspend fun nextPendingReminder(): Reminder? = mutex.withLock {
        ensureLoadedLocked()
        rawById.values
            .filter { it.isPendingToFire }
            .minWithOrNull(
                compareBy<Reminder> { it.effectiveTriggerAtEpochMillis ?: Long.MAX_VALUE }
                    .thenByDescending { it.level.tier },
            )
    }

    private suspend fun ensureLoadedLocked() {
        if (initialized) return
        val loaded = store.readAll()
        rawById.clear()
        for (item in loaded) {
            rawById[item.id] = item
        }
        initialized = true
        _visibleReminders.value = sortVisible(rawById.values.filter { !it.deleted })
    }

    private suspend fun persistAndPublishLocked(nowMillis: Long): List<Reminder> {
        val cutoff = nowMillis - TOMBSTONE_RETENTION_MILLIS
        val iter = rawById.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if (entry.value.deleted && entry.value.updatedAtEpochMillis < cutoff) {
                iter.remove()
            }
        }
        val all = rawById.values.toList()
        store.writeAll(all)
        _visibleReminders.value = sortVisible(all.filter { !it.deleted })
        return all
    }

    private fun sortVisible(items: List<Reminder>): List<Reminder> {
        return items.sortedWith(
            compareByDescending<Reminder> { it.enabled }
                .thenBy { if (it.enabled) (it.effectiveTriggerAtEpochMillis ?: Long.MAX_VALUE) else Long.MAX_VALUE }
                .thenByDescending { if (!it.enabled) it.updatedAtEpochMillis else 0L },
        )
    }

    companion object {
        private const val TOMBSTONE_RETENTION_MILLIS = 30L * 24L * 60L * 60L * 1000L
    }
}
