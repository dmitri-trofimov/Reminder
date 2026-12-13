package me.dmitritrofimov.reminder.shared.ipc

import kotlinx.serialization.Serializable
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

object ReminderIpcContract {
    const val AUTHORITY = "me.dmitritrofimov.reminder.provider"
    const val CONTENT_URI = "content://$AUTHORITY"
    const val PERMISSION_MANAGE = "me.dmitritrofimov.reminder.permission.MANAGE_REMINDERS"
    const val PROTOCOL_VERSION = 1

    const val METHOD_PING = "ping"
    const val METHOD_LIST = "list_reminders"
    const val METHOD_CREATE = "create_reminder"
    const val METHOD_UPDATE = "update_reminder"
    const val METHOD_DELETE = "delete_reminder"

    const val KEY_OK = "ok"
    const val KEY_DATA_JSON = "data_json"
    const val KEY_ERROR_CODE = "error_code"
    const val KEY_ERROR_MESSAGE = "error_message"
    const val KEY_PROTOCOL_VERSION = "protocol_version"

    const val ERR_UNKNOWN_METHOD = "UNKNOWN_METHOD"
    const val ERR_INVALID_ARGUMENT = "INVALID_ARGUMENT"
    const val ERR_NOT_FOUND = "NOT_FOUND"
    const val ERR_INTERNAL = "INTERNAL_ERROR"
}

@Serializable
data class ListRemindersRequest(
    val activeOnly: Boolean = false,
    val level: String? = null,
    val fromEpochMillis: Long? = null,
    val toEpochMillis: Long? = null,
)

@Serializable
data class CreateReminderRequest(
    val title: String,
    val triggerAtEpochMillis: Long? = null,
    val triggerAtIso: String? = null,
    val level: String? = null,
    val recurrence: RecurrenceRule? = null,
    val notes: String? = null,
    val snoozeDurationMinutes: Int? = null,
    val enabled: Boolean? = null,
)

@Serializable
data class UpdateReminderRequest(
    val id: String,
    val title: String? = null,
    val notes: String? = null,
    val triggerAtEpochMillis: Long? = null,
    val triggerAtIso: String? = null,
    val level: String? = null,
    val recurrence: RecurrenceRule? = null,
    val enabled: Boolean? = null,
    val snoozeDurationMinutes: Int? = null,
    val clearSnooze: Boolean? = null,
)

@Serializable
data class DeleteReminderRequest(
    val id: String,
)

@Serializable
data class ReminderDto(
    val id: String,
    val title: String,
    val notes: String,
    val triggerAtEpochMillis: Long,
    val triggerAtIso: String,
    val effectiveTriggerAtEpochMillis: Long?,
    val effectiveTriggerAtIso: String?,
    val level: ReminderLevel,
    val levelTier: Int,
    val recurrence: RecurrenceRule,
    val enabled: Boolean,
    val snoozedUntilEpochMillis: Long?,
    val snoozeDurationMinutes: Int,
    val updatedAtEpochMillis: Long,
)

@Serializable
data class ListRemindersResponse(
    val reminders: List<ReminderDto>,
)

@Serializable
data class SingleReminderResponse(
    val reminder: ReminderDto,
)

@Serializable
data class DeleteReminderResponse(
    val deleted: Boolean,
    val id: String,
)

@Serializable
data class PingResponse(
    val protocolVersion: Int,
    val app: String = "me.dmitritrofimov.reminder",
)

data class IpcCallResult(
    val ok: Boolean,
    val dataJson: String? = null,
    val errorCode: String? = null,
    val errorMessage: String? = null,
)
