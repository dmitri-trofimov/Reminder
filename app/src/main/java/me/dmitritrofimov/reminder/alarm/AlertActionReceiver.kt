package me.dmitritrofimov.reminder.alarm

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.ReminderAppGraph
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert

class AlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra(AlarmRingingService.EXTRA_REMINDER_ID) ?: return
        val instanceId = intent.getStringExtra(AlarmRingingService.EXTRA_INSTANCE_ID) ?: return
        val triggerAt = intent.getLongExtra(AlarmRingingService.EXTRA_TRIGGER_AT, System.currentTimeMillis())
        val snoozeMin = intent.getIntExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, 10)
        val isTest = intent.getBooleanExtra(AlarmRingingService.EXTRA_IS_TEST, false)

        val pendingResult = goAsync()
        val graph = ReminderAppGraph.get(context)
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
        const val ACTION_DISMISS = "me.dmitritrofimov.reminder.ACTION_DISMISS"
        const val ACTION_SNOOZE = "me.dmitritrofimov.reminder.ACTION_SNOOZE"

        fun createPendingIntent(
            context: Context,
            action: String,
            alert: ActiveAlert,
            requestCode: Int,
        ): PendingIntent {
            val intent = Intent(context, AlertActionReceiver::class.java).apply {
                this.action = action
                putExtra(AlarmRingingService.EXTRA_REMINDER_ID, alert.reminderId)
                putExtra(AlarmRingingService.EXTRA_INSTANCE_ID, alert.instanceId)
                putExtra(AlarmRingingService.EXTRA_TRIGGER_AT, alert.triggerAtEpochMillis)
                putExtra(AlarmRingingService.EXTRA_SNOOZE_MIN, alert.snoozeDurationMinutes)
                putExtra(AlarmRingingService.EXTRA_IS_TEST, alert.isTest)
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
