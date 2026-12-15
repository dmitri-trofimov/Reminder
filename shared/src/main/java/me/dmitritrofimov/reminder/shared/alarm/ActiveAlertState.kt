package me.dmitritrofimov.reminder.shared.alarm

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

data class ActiveAlert(
    val reminderId: String,
    val instanceId: String,
    val title: String,
    val notes: String,
    val level: ReminderLevel,
    val triggerAtEpochMillis: Long,
    val snoozeDurationMinutes: Int = Reminder.DEFAULT_SNOOZE_MINUTES,
    val snoozedFromEpochMillis: Long? = null,
    val isTest: Boolean = false,
    val silent: Boolean = false,
)

object ActiveAlertHolder {
    private val _activeAlert = MutableStateFlow<ActiveAlert?>(null)
    val activeAlert: StateFlow<ActiveAlert?> = _activeAlert.asStateFlow()

    // Tracks recently dismissed/snoozed instanceIds in-memory so late peer START pings never re-trigger them.
    private val settledInstances = LinkedHashSet<String>()

    @Synchronized
    fun isSettled(instanceId: String): Boolean = instanceId in settledInstances

    @Synchronized
    fun markSettled(instanceId: String) {
        if (settledInstances.size > 64) {
            val first = settledInstances.firstOrNull()
            if (first != null) settledInstances.remove(first)
        }
        settledInstances.add(instanceId)
    }

    @Synchronized
    fun setActive(alert: ActiveAlert) {
        _activeAlert.value = alert
    }

    @Synchronized
    fun clearIfMatches(instanceId: String? = null, reminderId: String? = null): Boolean {
        val current = _activeAlert.value ?: return false
        val matches = when {
            instanceId != null && current.instanceId == instanceId -> true
            reminderId != null && current.reminderId == reminderId -> true
            instanceId == null && reminderId == null -> true
            else -> false
        }
        if (matches) {
            _activeAlert.value = null
        }
        return matches
    }
}
