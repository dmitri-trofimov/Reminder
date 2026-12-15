package me.dmitritrofimov.reminder.shared.repository

import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.shared.storage.AtomicFileReminderStore
import me.dmitritrofimov.reminder.shared.storage.InMemoryReminderStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderRepositoryTest {

    private val zone = ZoneId.of("Europe/Tallinn")

    private class MutableClock(var currentMillis: Long, private val zoneId: ZoneId) : Clock() {
        override fun getZone(): ZoneId = zoneId
        override fun withZone(zone: ZoneId): Clock = MutableClock(currentMillis, zone)
        override fun instant(): Instant = Instant.ofEpochMilli(currentMillis)
    }

    @Test
    fun snoozePreservesRecurringCadenceAndDismissAdvancesNextOccurrence() = runTest {
        val baseTime = Instant.parse("2026-04-01T07:00:00Z").toEpochMilli()
        val clock = MutableClock(baseTime - 60_000L, zone)
        val repo = ReminderRepository(
            store = InMemoryReminderStore(),
            clock = clock,
            zoneIdProvider = { zone },
        )

        val created = repo.create(
            title = "Take vitamins",
            triggerAtEpochMillis = baseTime,
            level = ReminderLevel.URGENT,
            recurrence = RecurrenceRule(RecurrenceFrequency.DAILY),
            snoozeDurationMinutes = 10,
        )

        // Fire at baseTime
        clock.currentMillis = baseTime
        val due = repo.claimDueReminders()
        assertEquals(1, due.size)
        // Second claim at same instant must not re-fire
        assertTrue(repo.claimDueReminders().isEmpty())

        // Snooze 10 minutes
        val snoozed = repo.snooze(created.id)
        assertNotNull(snoozed)
        assertEquals(baseTime + 10 * 60_000L, snoozed!!.snoozedUntilEpochMillis)
        assertEquals(baseTime, snoozed.triggerAtEpochMillis)

        // Dismiss after snooze -> advances to next day at original wall-clock time
        clock.currentMillis = baseTime + 10 * 60_000L
        val dismissed = repo.dismiss(created.id)
        assertNotNull(dismissed)
        assertNull(dismissed!!.snoozedUntilEpochMillis)
        assertTrue(dismissed.enabled)
        assertEquals(baseTime + 24 * 60 * 60_000L, dismissed.triggerAtEpochMillis)
    }

    @Test
    fun oneShotDismissDisablesReminder() = runTest {
        val baseTime = Instant.parse("2026-04-01T07:00:00Z").toEpochMilli()
        val clock = MutableClock(baseTime, zone)
        val repo = ReminderRepository(store = InMemoryReminderStore(), clock = clock, zoneIdProvider = { zone })

        val created = repo.create(
            title = "Pay bills",
            triggerAtEpochMillis = baseTime,
            level = ReminderLevel.CRITICAL,
        )
        val dismissed = repo.dismiss(created.id)
        assertNotNull(dismissed)
        assertFalse(dismissed!!.enabled)
        assertNull(repo.nextPendingReminder())
    }

    @Test
    fun tombstoneDeleteSurvivesStaleRemoteSnapshotMerge() = runTest {
        val baseTime = Instant.parse("2026-04-01T07:00:00Z").toEpochMilli()
        val clock = MutableClock(baseTime, zone)
        val repoPhone = ReminderRepository(store = InMemoryReminderStore(), clock = clock, zoneIdProvider = { zone })
        val repoWatch = ReminderRepository(store = InMemoryReminderStore(), clock = clock, zoneIdProvider = { zone })

        val item = repoPhone.create(
            title = "Call bank",
            triggerAtEpochMillis = baseTime + 3_600_000L,
            level = ReminderLevel.URGENT,
        )
        // Sync initial snapshot Phone -> Watch
        assertTrue(repoWatch.mergeRemoteSnapshot(repoPhone.getAllIncludingDeleted()))
        assertEquals(1, repoWatch.list().size)

        // Delete on Watch at t + 10s
        clock.currentMillis = baseTime + 10_000L
        assertNotNull(repoWatch.delete(item.id))
        assertEquals(0, repoWatch.list().size)

        // Sync Watch -> Phone
        assertTrue(repoPhone.mergeRemoteSnapshot(repoWatch.getAllIncludingDeleted()))
        assertEquals(0, repoPhone.list().size)

        // A stale older snapshot containing the undeleted item must NOT resurrect it
        val staleCopy = listOf(item)
        assertFalse(repoPhone.mergeRemoteSnapshot(staleCopy))
        assertEquals(0, repoPhone.list().size)
    }

    @Test
    fun restoreAfterDeleteReenablesReminderAndWinsPeerSync() = runTest {
        val baseTime = Instant.parse("2026-04-01T07:00:00Z").toEpochMilli()
        val clock = MutableClock(baseTime, zone)
        var mutationCount = 0
        val repoPhone = ReminderRepository(
            store = InMemoryReminderStore(),
            clock = clock,
            zoneIdProvider = { zone },
            onLocalMutation = { mutationCount++ },
        )
        val repoWatch = ReminderRepository(
            store = InMemoryReminderStore(),
            clock = clock,
            zoneIdProvider = { zone },
        )

        val created = repoPhone.create(
            title = "Water plants",
            triggerAtEpochMillis = baseTime + 3_600_000L,
            level = ReminderLevel.URGENT,
            notes = "Balcony too",
        )
        val snoozed = repoPhone.snooze(created.id, customMinutes = 15)!!
        assertTrue(repoWatch.mergeRemoteSnapshot(repoPhone.getAllIncludingDeleted()))

        // Delete on Phone and sync tombstone to Watch
        clock.currentMillis = baseTime + 5_000L
        val tombstone = repoPhone.delete(snoozed.id)
        assertNotNull(tombstone)
        assertEquals(0, repoPhone.list().size)
        assertNull(repoPhone.nextPendingReminder())
        assertTrue(repoWatch.mergeRemoteSnapshot(repoPhone.getAllIncludingDeleted()))
        assertEquals(0, repoWatch.list().size)

        // Undo / restore on Phone even at the exact same clock tick
        val mutationsBeforeRestore = mutationCount
        val restored = repoPhone.restore(snoozed)
        assertFalse(restored.deleted)
        assertTrue(restored.enabled)
        assertEquals(snoozed.snoozedUntilEpochMillis, restored.snoozedUntilEpochMillis)
        assertEquals("Balcony too", restored.notes)
        assertTrue(restored.updatedAtEpochMillis > tombstone!!.updatedAtEpochMillis)
        assertEquals(mutationsBeforeRestore + 1, mutationCount)
        assertEquals(restored.id, repoPhone.nextPendingReminder()?.id)

        // Watch accepts restored snapshot over the earlier tombstone
        assertTrue(repoWatch.mergeRemoteSnapshot(repoPhone.getAllIncludingDeleted()))
        assertEquals(1, repoWatch.list().size)
        assertEquals(restored.id, repoWatch.nextPendingReminder()?.id)
    }

    @Test
    fun atomicFileStorePersistsAcrossReload() = runTest {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "reminder_test_${System.nanoTime()}")
        val storeFile = File(tempDir, "reminders.json")
        try {
            val baseTime = Instant.parse("2026-04-01T07:00:00Z").toEpochMilli()
            val clock = MutableClock(baseTime, zone)
            val repo1 = ReminderRepository(AtomicFileReminderStore(storeFile), clock, { zone })
            val created = repo1.create("Dentist", baseTime + 60_000L, ReminderLevel.STANDARD, notes = "Bring ID")

            val repo2 = ReminderRepository(AtomicFileReminderStore(storeFile), clock, { zone })
            val loaded = repo2.getById(created.id)
            assertNotNull(loaded)
            assertEquals("Dentist", loaded!!.title)
            assertEquals("Bring ID", loaded.notes)
            assertEquals(ReminderLevel.STANDARD, loaded.level)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
