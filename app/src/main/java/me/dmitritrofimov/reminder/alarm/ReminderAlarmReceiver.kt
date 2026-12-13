package me.dmitritrofimov.reminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.ReminderAppGraph

class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val graph = ReminderAppGraph.get(context)
        graph.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_FIRE_ALARM -> graph.coordinator.handleAlarmTick()
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_MY_PACKAGE_REPLACED,
                    Intent.ACTION_TIME_CHANGED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
                    -> {
                        graph.coordinator.initializeAndSync()
                    }
                    else -> graph.coordinator.rescheduleNextAlarm()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE_ALARM = "me.dmitritrofimov.reminder.ACTION_FIRE_ALARM"
    }
}
