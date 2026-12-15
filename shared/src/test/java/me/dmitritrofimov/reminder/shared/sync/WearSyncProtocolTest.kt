package me.dmitritrofimov.reminder.shared.sync

import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WearSyncProtocolTest {

    @Test
    fun ringEventRoundTripsSilentFlag() {
        val original = RingEventPayload(
            type = RingEventType.START,
            reminderId = "test-critical",
            instanceId = "test-critical:12345",
            title = "Test critical reminder",
            notes = "Silent preview",
            level = ReminderLevel.CRITICAL,
            triggerAtEpochMillis = 12345L,
            sentAtEpochMillis = 12345L,
            silent = true,
        )

        val encoded = WearDataLayerClient.DefaultJson.encodeToString(RingEventPayload.serializer(), original)
        val decoded = WearDataLayerClient.DefaultJson.decodeFromString(RingEventPayload.serializer(), encoded)

        assertTrue(decoded.silent)
        assertEquals(original, decoded)
    }

    @Test
    fun ringEventDefaultsSilentToFalseWhenOmitted() {
        val legacyJson = """{"type":"START","reminderId":"test-urgent","instanceId":"test-urgent:1","level":"URGENT"}"""
        val decoded = WearDataLayerClient.DefaultJson.decodeFromString(RingEventPayload.serializer(), legacyJson)

        assertFalse(decoded.silent)
    }
}
