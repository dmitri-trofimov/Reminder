package dev.vibecoder.reminders.wear.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import dev.vibecoder.reminders.wear.WearAppGraph

class WearAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val graph = WearAppGraph.get(context)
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
        const val ACTION_FIRE_ALARM = "dev.vibecoder.reminders.wear.ACTION_FIRE_ALARM"
    }
}
