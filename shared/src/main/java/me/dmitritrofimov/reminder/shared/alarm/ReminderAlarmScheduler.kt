package me.dmitritrofimov.reminder.shared.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

interface AlarmTriggerIntentFactory {
    fun createAlarmReceiverIntent(context: Context): Intent
    fun createShowAlarmIntent(context: Context): Intent
}

class ReminderAlarmScheduler(
    private val context: Context,
    private val intentFactory: AlarmTriggerIntentFactory,
) {
    private val alarmManager: AlarmManager by lazy {
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun scheduleNext(nextReminder: Reminder?) {
        val triggerPendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_ALARM,
            intentFactory.createAlarmReceiverIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        if (nextReminder == null) {
            alarmManager.cancel(triggerPendingIntent)
            return
        }

        val triggerAt = nextReminder.effectiveTriggerAtEpochMillis ?: run {
            alarmManager.cancel(triggerPendingIntent)
            return
        }

        val fireAt = maxOf(triggerAt, System.currentTimeMillis() + 500L)

        try {
            when (nextReminder.level) {
                ReminderLevel.URGENT, ReminderLevel.CRITICAL -> {
                    if (canScheduleExactAlarms()) {
                        val showIntent = PendingIntent.getActivity(
                            context,
                            REQUEST_CODE_SHOW_ALARM,
                            intentFactory.createShowAlarmIntent(context),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        )
                        val info = AlarmManager.AlarmClockInfo(fireAt, showIntent)
                        alarmManager.setAlarmClock(info, triggerPendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, triggerPendingIntent)
                    }
                }

                ReminderLevel.STANDARD -> {
                    if (canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, triggerPendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, triggerPendingIntent)
                    }
                }
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm permission missing; falling back to inexact idle-allowed alarm", se)
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt, triggerPendingIntent)
        }
    }

    companion object {
        private const val TAG = "ReminderAlarmScheduler"
        private const val REQUEST_CODE_NEXT_ALARM = 1001
        private const val REQUEST_CODE_SHOW_ALARM = 1002
    }
}
