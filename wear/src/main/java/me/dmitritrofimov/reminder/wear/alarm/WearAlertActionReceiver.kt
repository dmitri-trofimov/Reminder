package me.dmitritrofimov.reminder.wear.alarm

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.wear.WearAppGraph

class WearAlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(WearAlarmRingingService.EXTRA_REMINDER_ID) ?: return
        val instanceId = intent.getStringExtra(WearAlarmRingingService.EXTRA_INSTANCE_ID) ?: return
        val triggerAt = intent.getLongExtra(WearAlarmRingingService.EXTRA_TRIGGER_AT, System.currentTimeMillis())
        val snoozeMin = intent.getIntExtra(WearAlarmRingingService.EXTRA_SNOOZE_MIN, 10)
        val isTest = intent.getBooleanExtra(WearAlarmRingingService.EXTRA_IS_TEST, false)

        val pendingResult = goAsync()
        val graph = WearAppGraph.get(context)
        graph.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_DISMISS -> graph.coordinator.userDismiss(
                        reminderId = reminderId,
                        instanceId = instanceId,
                        firedAtEpochMillis = triggerAt,
                        isTest = isTest,
                    )
                    ACTION_SNOOZE -> graph.coordinator.userSnooze(
                        reminderId = reminderId,
                        instanceId = instanceId,
                        customMinutes = snoozeMin,
                        isTest = isTest,
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DISMISS = "me.dmitritrofimov.reminder.wear.ACTION_DISMISS"
        const val ACTION_SNOOZE = "me.dmitritrofimov.reminder.wear.ACTION_SNOOZE"

        fun createPendingIntent(
            context: Context,
            action: String,
            alert: ActiveAlert,
            requestCode: Int,
        ): PendingIntent {
            val intent = Intent(context, WearAlertActionReceiver::class.java).apply {
                this.action = action
                putExtra(WearAlarmRingingService.EXTRA_REMINDER_ID, alert.reminderId)
                putExtra(WearAlarmRingingService.EXTRA_INSTANCE_ID, alert.instanceId)
                putExtra(WearAlarmRingingService.EXTRA_TRIGGER_AT, alert.triggerAtEpochMillis)
                putExtra(WearAlarmRingingService.EXTRA_SNOOZE_MIN, alert.snoozeDurationMinutes)
                putExtra(WearAlarmRingingService.EXTRA_IS_TEST, alert.isTest)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
