package me.dmitritrofimov.reminder.shared.ipc

import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.shared.repository.ReminderRepository
import me.dmitritrofimov.reminder.shared.storage.InMemoryReminderStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderIpcDispatcherTest {

    private val zone = ZoneId.of("Europe/Tallinn")
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun fullCrudLifecycleThroughIpcDispatcher() = runTest {
        val fixedNow = Instant.parse("2026-05-01T08:00:00Z")
        val repo = ReminderRepository(
            store = InMemoryReminderStore(),
            clock = Clock.fixed(fixedNow, zone),
            zoneIdProvider = { zone },
        )
        val dispatcher = ReminderIpcDispatcher(repository = repo, zoneIdProvider = { zone })

        // 1. Ping
        val ping = dispatcher.dispatch(ReminderIpcContract.METHOD_PING, null)
        assertTrue(ping.ok)
        val pingBody = json.decodeFromString(PingResponse.serializer(), ping.dataJson!!)
        assertEquals(ReminderIpcContract.PROTOCOL_VERSION, pingBody.protocolVersion)

        // 2. Create with local ISO datetime and tier string "3"
        val createRes = dispatcher.dispatch(
            ReminderIpcContract.METHOD_CREATE,
            """{"title":"Pay electricity bill","triggerAtIso":"2026-05-25T10:00:00","level":"3","notes":"Before noon"}""",
        )
        assertTrue(createRes.ok)
        val created = json.decodeFromString(SingleReminderResponse.serializer(), createRes.dataJson!!).reminder
        assertEquals("Pay electricity bill", created.title)
        assertEquals(ReminderLevel.CRITICAL, created.level)
        assertEquals(3, created.levelTier)
        assertEquals("Before noon", created.notes)

        // 3. List with level filter
        val listRes = dispatcher.dispatch(
            ReminderIpcContract.METHOD_LIST,
            """{"activeOnly":true,"level":"critical"}""",
        )
        assertTrue(listRes.ok)
        val listed = json.decodeFromString(ListRemindersResponse.serializer(), listRes.dataJson!!).reminders
        assertEquals(1, listed.size)
        assertEquals(created.id, listed[0].id)

        // 4. Update title and level
        val updateRes = dispatcher.dispatch(
            ReminderIpcContract.METHOD_UPDATE,
            """{"id":"${created.id}","title":"Pay utility bills","level":"URGENT"}""",
        )
        assertTrue(updateRes.ok)
        val updated = json.decodeFromString(SingleReminderResponse.serializer(), updateRes.dataJson!!).reminder
        assertEquals("Pay utility bills", updated.title)
        assertEquals(ReminderLevel.URGENT, updated.level)
        assertEquals("Before noon", updated.notes) // preserved!

        // 5. Delete
        val deleteRes = dispatcher.dispatch(
            ReminderIpcContract.METHOD_DELETE,
            """{"id":"${created.id}"}""",
        )
        assertTrue(deleteRes.ok)
        val deleted = json.decodeFromString(DeleteReminderResponse.serializer(), deleteRes.dataJson!!)
        assertTrue(deleted.deleted)

        // 6. Second delete returns NOT_FOUND
        val deleteAgain = dispatcher.dispatch(
            ReminderIpcContract.METHOD_DELETE,
            """{"id":"${created.id}"}""",
        )
        assertFalse(deleteAgain.ok)
        assertEquals(ReminderIpcContract.ERR_NOT_FOUND, deleteAgain.errorCode)
    }

    @Test
    fun rejectsUnknownMethodAndInvalidPayloadCleanly() = runTest {
        val repo = ReminderRepository(store = InMemoryReminderStore(), zoneIdProvider = { zone })
        val dispatcher = ReminderIpcDispatcher(repository = repo, zoneIdProvider = { zone })

        val unknown = dispatcher.dispatch("bogus_method", null)
        assertFalse(unknown.ok)
        assertEquals(ReminderIpcContract.ERR_UNKNOWN_METHOD, unknown.errorCode)

        val missingTime = dispatcher.dispatch(
            ReminderIpcContract.METHOD_CREATE,
            """{"title":"No time given"}""",
        )
        assertFalse(missingTime.ok)
        assertEquals(ReminderIpcContract.ERR_INVALID_ARGUMENT, missingTime.errorCode)
        assertNotNull(missingTime.errorMessage)
    }

    @Test
    fun parseFlexibleSupportsStandardUrgentCriticalAndTierAliases() {
        assertEquals(ReminderLevel.STANDARD, ReminderLevel.parseFlexible("standard"))
        assertEquals(ReminderLevel.STANDARD, ReminderLevel.parseFlexible("notification"))
        assertEquals(ReminderLevel.STANDARD, ReminderLevel.parseFlexible("1"))

        assertEquals(ReminderLevel.URGENT, ReminderLevel.parseFlexible("urgent"))
        assertEquals(ReminderLevel.URGENT, ReminderLevel.parseFlexible("alarm"))
        assertEquals(ReminderLevel.URGENT, ReminderLevel.parseFlexible("2"))

        assertEquals(ReminderLevel.CRITICAL, ReminderLevel.parseFlexible("critical"))
        assertEquals(ReminderLevel.CRITICAL, ReminderLevel.parseFlexible("high"))
        assertEquals(ReminderLevel.CRITICAL, ReminderLevel.parseFlexible("3"))
    }
}
