package me.dmitritrofimov.reminder.shared.ipc

import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.shared.repository.ReminderRepository

class ReminderIpcDispatcher(
    private val repository: ReminderRepository,
    private val zoneIdProvider: () -> ZoneId = { ZoneId.systemDefault() },
    private val json: Json = DefaultJson,
) {
    suspend fun dispatch(method: String, argJson: String?): IpcCallResult {
        return try {
            when (method) {
                ReminderIpcContract.METHOD_PING -> {
                    val payload = json.encodeToString(
                        PingResponse(protocolVersion = ReminderIpcContract.PROTOCOL_VERSION),
                    )
                    IpcCallResult(ok = true, dataJson = payload)
                }

                ReminderIpcContract.METHOD_LIST -> handleList(argJson)
                ReminderIpcContract.METHOD_CREATE -> handleCreate(argJson)
                ReminderIpcContract.METHOD_UPDATE -> handleUpdate(argJson)
                ReminderIpcContract.METHOD_DELETE -> handleDelete(argJson)

                else -> IpcCallResult(
                    ok = false,
                    errorCode = ReminderIpcContract.ERR_UNKNOWN_METHOD,
                    errorMessage = "Unsupported method: $method",
                )
            }
        } catch (e: IllegalArgumentException) {
            IpcCallResult(
                ok = false,
                errorCode = ReminderIpcContract.ERR_INVALID_ARGUMENT,
                errorMessage = e.message ?: "Invalid argument",
            )
        } catch (e: Exception) {
            IpcCallResult(
                ok = false,
                errorCode = ReminderIpcContract.ERR_INTERNAL,
                errorMessage = e.message ?: "Unexpected error",
            )
        }
    }

    private suspend fun handleList(argJson: String?): IpcCallResult {
        val req = if (argJson.isNullOrBlank()) {
            ListRemindersRequest()
        } else {
            json.decodeFromString(ListRemindersRequest.serializer(), argJson)
        }
        val level = if (req.level != null) {
            ReminderLevel.parseFlexible(req.level)
                ?: throw IllegalArgumentException("Invalid reminder level: ${req.level}")
        } else {
            null
        }
        val zone = zoneIdProvider()
        val items = repository.list(
            activeOnly = req.activeOnly,
            level = level,
            fromEpochMillis = req.fromEpochMillis,
            toEpochMillis = req.toEpochMillis,
        ).map { it.toDto(zone) }
        return IpcCallResult(
            ok = true,
            dataJson = json.encodeToString(ListRemindersResponse(reminders = items)),
        )
    }

    private suspend fun handleCreate(argJson: String?): IpcCallResult {
        require(!argJson.isNullOrBlank()) { "create_reminder requires a JSON payload" }
        val req = json.decodeFromString(CreateReminderRequest.serializer(), argJson)
        val zone = zoneIdProvider()
        val triggerMillis = resolveTriggerMillis(req.triggerAtEpochMillis, req.triggerAtIso, zone)
            ?: throw IllegalArgumentException("Either triggerAtEpochMillis or triggerAtIso is required")
        val level = if (req.level != null) {
            ReminderLevel.parseFlexible(req.level)
                ?: throw IllegalArgumentException("Invalid reminder level: ${req.level}")
        } else {
            ReminderLevel.URGENT
        }
        val created = repository.create(
            title = req.title,
            triggerAtEpochMillis = triggerMillis,
            level = level,
            recurrence = req.recurrence ?: RecurrenceRule(),
            notes = req.notes.orEmpty(),
            snoozeDurationMinutes = req.snoozeDurationMinutes ?: Reminder.DEFAULT_SNOOZE_MINUTES,
            enabled = req.enabled ?: true,
        )
        return IpcCallResult(
            ok = true,
            dataJson = json.encodeToString(SingleReminderResponse(reminder = created.toDto(zone))),
        )
    }

    private suspend fun handleUpdate(argJson: String?): IpcCallResult {
        require(!argJson.isNullOrBlank()) { "update_reminder requires a JSON payload" }
        val req = json.decodeFromString(UpdateReminderRequest.serializer(), argJson)
        require(req.id.isNotBlank()) { "Reminder id is required" }
        val zone = zoneIdProvider()
        val triggerMillis = if (req.triggerAtEpochMillis != null || req.triggerAtIso != null) {
            resolveTriggerMillis(req.triggerAtEpochMillis, req.triggerAtIso, zone)
                ?: throw IllegalArgumentException("Invalid trigger timestamp")
        } else {
            null
        }
        val level = if (req.level != null) {
            ReminderLevel.parseFlexible(req.level)
                ?: throw IllegalArgumentException("Invalid reminder level: ${req.level}")
        } else {
            null
        }
        val updated = repository.update(
            id = req.id,
            title = req.title,
            notes = req.notes,
            triggerAtEpochMillis = triggerMillis,
            level = level,
            recurrence = req.recurrence,
            enabled = req.enabled,
            snoozeDurationMinutes = req.snoozeDurationMinutes,
            clearSnooze = req.clearSnooze ?: false,
        ) ?: return IpcCallResult(
            ok = false,
            errorCode = ReminderIpcContract.ERR_NOT_FOUND,
            errorMessage = "Reminder not found: ${req.id}",
        )
        return IpcCallResult(
            ok = true,
            dataJson = json.encodeToString(SingleReminderResponse(reminder = updated.toDto(zone))),
        )
    }

    private suspend fun handleDelete(argJson: String?): IpcCallResult {
        require(!argJson.isNullOrBlank()) { "delete_reminder requires a JSON payload" }
        val req = json.decodeFromString(DeleteReminderRequest.serializer(), argJson)
        require(req.id.isNotBlank()) { "Reminder id is required" }
        val deleted = repository.delete(req.id) ?: return IpcCallResult(
            ok = false,
            errorCode = ReminderIpcContract.ERR_NOT_FOUND,
            errorMessage = "Reminder not found: ${req.id}",
        )
        return IpcCallResult(
            ok = true,
            dataJson = json.encodeToString(DeleteReminderResponse(deleted = true, id = deleted.id)),
        )
    }

    private fun resolveTriggerMillis(epochMillis: Long?, iso: String?, zone: ZoneId): Long? {
        if (epochMillis != null) return epochMillis
        val raw = iso?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { Instant.parse(raw).toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
            .recoverCatching { ZonedDateTime.parse(raw).toInstant().toEpochMilli() }
            .recoverCatching { LocalDateTime.parse(raw).atZone(zone).toInstant().toEpochMilli() }
            .getOrElse {
                throw IllegalArgumentException("Unparseable ISO-8601 timestamp: $raw")
            }
    }

    private fun Reminder.toDto(zone: ZoneId): ReminderDto {
        val triggerIso = Instant.ofEpochMilli(triggerAtEpochMillis).atZone(zone).toOffsetDateTime().toString()
        val effective = effectiveTriggerAtEpochMillis
        val effectiveIso = effective?.let { Instant.ofEpochMilli(it).atZone(zone).toOffsetDateTime().toString() }
        return ReminderDto(
            id = id,
            title = title,
            notes = notes,
            triggerAtEpochMillis = triggerAtEpochMillis,
            triggerAtIso = triggerIso,
            effectiveTriggerAtEpochMillis = effective,
            effectiveTriggerAtIso = effectiveIso,
            level = level,
            levelTier = level.tier,
            recurrence = recurrence,
            enabled = enabled,
            snoozedUntilEpochMillis = snoozedUntilEpochMillis,
            snoozeDurationMinutes = snoozeDurationMinutes,
            updatedAtEpochMillis = updatedAtEpochMillis,
        )
    }

    companion object {
        val DefaultJson: Json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
