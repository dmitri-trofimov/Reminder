package me.dmitritrofimov.reminder.shared.alarm

import android.util.Log
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.shared.repository.ReminderRepository
import me.dmitritrofimov.reminder.shared.sync.RingEventPayload
import me.dmitritrofimov.reminder.shared.sync.RingEventType
import me.dmitritrofimov.reminder.shared.sync.WearDataLayerClient

interface ReminderPlatformBridge {
    fun showStandardNotification(alert: ActiveAlert)
    fun cancelStandardNotification(reminderId: String)
    fun startRingingService(alert: ActiveAlert)
    fun stopRingingService()
}

/**
 * Coordinates repository mutations, AlarmManager scheduling, Wear Data Layer snapshot sync,
 * and real-time Phone <-> Watch ring/dismiss/snooze events.
 */
class ReminderCoordinator(
    val repository: ReminderRepository,
    private val scheduler: ReminderAlarmScheduler,
    private val wearClient: WearDataLayerClient,
    private val platformBridge: ReminderPlatformBridge,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    suspend fun initializeAndSync() {
        repository.initialize()
        val remoteSnapshots = wearClient.fetchSnapshots()
        for (snapshot in remoteSnapshots) {
            repository.mergeRemoteSnapshot(snapshot)
        }
        rescheduleNextAlarm()
    }

    suspend fun onLocalRepositoryChanged(allRemindersIncludingDeleted: List<Reminder>) {
        rescheduleNextAlarm()
        scope.launch {
            wearClient.pushSnapshot(allRemindersIncludingDeleted)
        }
    }

    suspend fun rescheduleNextAlarm() {
        val next = repository.nextPendingReminder()
        scheduler.scheduleNext(next)
    }

    suspend fun requestPeerSync() {
        wearClient.sendRingEvent(
            RingEventPayload(
                type = RingEventType.SYNC_REQUEST,
                sentAtEpochMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun handleAlarmTick() {
        repository.initialize()
        val due = repository.claimDueReminders()
        rescheduleNextAlarm()
        if (due.isEmpty()) return

        var topRingingAlert: ActiveAlert? = null
        for (reminder in due) {
            val fireAt = reminder.lastFiredAtEpochMillis ?: reminder.triggerAtEpochMillis
            val snoozedFrom = if (reminder.snoozedUntilEpochMillis != null && reminder.triggerAtEpochMillis < fireAt) {
                reminder.triggerAtEpochMillis
            } else {
                null
            }
            val alert = ActiveAlert(
                reminderId = reminder.id,
                instanceId = reminder.instanceId(fireAt),
                title = reminder.title,
                notes = reminder.notes,
                level = reminder.level,
                triggerAtEpochMillis = fireAt,
                snoozeDurationMinutes = reminder.snoozeDurationMinutes,
                snoozedFromEpochMillis = snoozedFrom,
            )
            if (ActiveAlertHolder.isSettled(alert.instanceId)) continue

            if (reminder.level == ReminderLevel.STANDARD) {
                platformBridge.showStandardNotification(alert)
                sendStartEventAsync(alert)
            } else if (topRingingAlert == null || alert.level.tier > topRingingAlert.level.tier) {
                topRingingAlert = alert
            }
        }

        if (topRingingAlert != null) {
            ActiveAlertHolder.setActive(topRingingAlert)
            platformBridge.startRingingService(topRingingAlert)
            sendStartEventAsync(topRingingAlert)
        }
    }

    suspend fun triggerTestAlert(
        level: ReminderLevel,
        title: String,
        notes: String = "",
        notifyPeer: Boolean = true,
        silent: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        val id = "test-${level.name.lowercase()}"
        val alert = ActiveAlert(
            reminderId = id,
            instanceId = "$id:$now",
            title = title,
            notes = notes,
            level = level,
            triggerAtEpochMillis = now,
            snoozeDurationMinutes = Reminder.DEFAULT_SNOOZE_MINUTES,
            isTest = true,
            silent = silent,
        )
        if (level == ReminderLevel.STANDARD) {
            platformBridge.showStandardNotification(alert)
        } else {
            ActiveAlertHolder.setActive(alert)
            platformBridge.startRingingService(alert)
        }
        if (notifyPeer) {
            sendStartEventAsync(alert)
        }
    }

    suspend fun userDismiss(
        reminderId: String,
        instanceId: String,
        firedAtEpochMillis: Long,
        isTest: Boolean = false,
    ) = withContext(NonCancellable) {
        ActiveAlertHolder.markSettled(instanceId)
        ActiveAlertHolder.clearIfMatches(instanceId = instanceId, reminderId = reminderId)
        platformBridge.stopRingingService()
        platformBridge.cancelStandardNotification(reminderId)

        if (!isTest) {
            repository.dismiss(id = reminderId, firedAtEpochMillis = firedAtEpochMillis, notifySync = true)
            rescheduleNextAlarm()
        }

        wearClient.sendRingEvent(
            RingEventPayload(
                type = RingEventType.DISMISS,
                reminderId = reminderId,
                instanceId = instanceId,
                triggerAtEpochMillis = firedAtEpochMillis,
                sentAtEpochMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun userSnooze(
        reminderId: String,
        instanceId: String,
        customMinutes: Int? = null,
        isTest: Boolean = false,
    ) = withContext(NonCancellable) {
        ActiveAlertHolder.markSettled(instanceId)
        ActiveAlertHolder.clearIfMatches(instanceId = instanceId, reminderId = reminderId)
        platformBridge.stopRingingService()
        platformBridge.cancelStandardNotification(reminderId)

        var snoozedUntil: Long? = null
        if (!isTest) {
            val updated = repository.snooze(
                id = reminderId,
                customMinutes = customMinutes,
                notifySync = true,
            )
            snoozedUntil = updated?.snoozedUntilEpochMillis
            rescheduleNextAlarm()
        }

        wearClient.sendRingEvent(
            RingEventPayload(
                type = RingEventType.SNOOZE,
                reminderId = reminderId,
                instanceId = instanceId,
                snoozedUntilEpochMillis = snoozedUntil,
                sentAtEpochMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun onRemoteSnapshotReceived(remoteReminders: List<Reminder>) {
        repository.initialize()
        val changed = repository.mergeRemoteSnapshot(remoteReminders)
        if (changed) {
            rescheduleNextAlarm()
        }
    }

    suspend fun onRemoteRingEvent(event: RingEventPayload) {
        if (event.type != RingEventType.SYNC_REQUEST && event.sentAtEpochMillis > 0L) {
            val ageMillis = abs(System.currentTimeMillis() - event.sentAtEpochMillis)
            if (ageMillis > MAX_RING_EVENT_AGE_MILLIS) {
                Log.i(TAG, "Ignoring stale ${event.type} event (age=${ageMillis}ms) instance=${event.instanceId}")
                return
            }
        }
        if (event.type != RingEventType.START) {
            repository.initialize()
        }
        when (event.type) {
            RingEventType.START -> {
                if (ActiveAlertHolder.isSettled(event.instanceId)) return
                val existingActive = ActiveAlertHolder.activeAlert.value
                if (existingActive?.instanceId == event.instanceId) return

                val isTest = event.reminderId.startsWith("test-")
                val alert = ActiveAlert(
                    reminderId = event.reminderId,
                    instanceId = event.instanceId,
                    title = event.title,
                    notes = event.notes,
                    level = event.level,
                    triggerAtEpochMillis = event.triggerAtEpochMillis,
                    snoozeDurationMinutes = event.snoozeDurationMinutes,
                    snoozedFromEpochMillis = event.snoozedFromEpochMillis,
                    isTest = isTest,
                    silent = event.silent,
                )
                if (event.level == ReminderLevel.STANDARD) {
                    platformBridge.showStandardNotification(alert)
                } else {
                    ActiveAlertHolder.setActive(alert)
                    platformBridge.startRingingService(alert)
                }
            }

            RingEventType.DISMISS -> {
                val alreadySettled = ActiveAlertHolder.isSettled(event.instanceId)
                val activeMatches = ActiveAlertHolder.activeAlert.value?.let {
                    it.instanceId == event.instanceId || it.reminderId == event.reminderId
                } == true
                if (alreadySettled && !activeMatches) return

                ActiveAlertHolder.markSettled(event.instanceId)
                val cleared = ActiveAlertHolder.clearIfMatches(
                    instanceId = event.instanceId,
                    reminderId = event.reminderId,
                )
                Log.i(TAG, "Remote DISMISS instance=${event.instanceId} cleared=$cleared")
                if (cleared) {
                    platformBridge.stopRingingService()
                }
                platformBridge.cancelStandardNotification(event.reminderId)
                if (!alreadySettled && !event.reminderId.startsWith("test-")) {
                    repository.dismiss(
                        id = event.reminderId,
                        firedAtEpochMillis = event.triggerAtEpochMillis.takeIf { it > 0L },
                        notifySync = false,
                    )
                    rescheduleNextAlarm()
                }
            }

            RingEventType.SNOOZE -> {
                val alreadySettled = ActiveAlertHolder.isSettled(event.instanceId)
                val activeMatches = ActiveAlertHolder.activeAlert.value?.let {
                    it.instanceId == event.instanceId || it.reminderId == event.reminderId
                } == true
                if (alreadySettled && !activeMatches) return

                ActiveAlertHolder.markSettled(event.instanceId)
                val cleared = ActiveAlertHolder.clearIfMatches(
                    instanceId = event.instanceId,
                    reminderId = event.reminderId,
                )
                Log.i(TAG, "Remote SNOOZE instance=${event.instanceId} cleared=$cleared")
                if (cleared) {
                    platformBridge.stopRingingService()
                }
                platformBridge.cancelStandardNotification(event.reminderId)
                if (!alreadySettled && !event.reminderId.startsWith("test-")) {
                    repository.snooze(
                        id = event.reminderId,
                        exactSnoozeUntilEpochMillis = event.snoozedUntilEpochMillis,
                        notifySync = false,
                    )
                    rescheduleNextAlarm()
                }
            }

            RingEventType.SYNC_REQUEST -> {
                val all = repository.getAllIncludingDeleted()
                wearClient.pushSnapshot(all)
            }
        }
    }

    companion object {
        private const val TAG = "ReminderSync"
        private const val MAX_RING_EVENT_AGE_MILLIS = 60_000L
    }

    private fun sendStartEventAsync(alert: ActiveAlert) {
        scope.launch {
            wearClient.sendRingEvent(
                RingEventPayload(
                    type = RingEventType.START,
                    reminderId = alert.reminderId,
                    instanceId = alert.instanceId,
                    title = alert.title,
                    notes = alert.notes,
                    level = alert.level,
                    triggerAtEpochMillis = alert.triggerAtEpochMillis,
                    snoozedFromEpochMillis = alert.snoozedFromEpochMillis,
                    snoozeDurationMinutes = alert.snoozeDurationMinutes,
                    sentAtEpochMillis = System.currentTimeMillis(),
                    silent = alert.silent,
                ),
            )
        }
    }
}
