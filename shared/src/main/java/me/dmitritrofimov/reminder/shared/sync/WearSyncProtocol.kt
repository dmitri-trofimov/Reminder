package me.dmitritrofimov.reminder.shared.sync

import kotlinx.serialization.Serializable
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

object WearSyncProtocol {
    const val PATH_SNAPSHOT = "/reminder/snapshot"
    const val PATH_RING_EVENT = "/reminder/ring_event"

    const val KEY_SNAPSHOT_JSON = "snapshot_json"
    const val KEY_RING_EVENT_JSON = "ring_event_json"
    const val KEY_SENT_AT_MILLIS = "sent_at_millis"
}

@Serializable
data class ReminderSnapshotPayload(
    val version: Int = 1,
    val sentAtEpochMillis: Long,
    val reminders: List<Reminder>,
)

@Serializable
enum class RingEventType {
    START,
    DISMISS,
    SNOOZE,
    SYNC_REQUEST,
}

@Serializable
data class RingEventPayload(
    val type: RingEventType,
    val reminderId: String = "",
    val instanceId: String = "",
    val title: String = "",
    val notes: String = "",
    val level: ReminderLevel = ReminderLevel.URGENT,
    val triggerAtEpochMillis: Long = 0L,
    val snoozedUntilEpochMillis: Long? = null,
    val snoozedFromEpochMillis: Long? = null,
    val snoozeDurationMinutes: Int = Reminder.DEFAULT_SNOOZE_MINUTES,
    val sentAtEpochMillis: Long = 0L,
    val silent: Boolean = false,
)
