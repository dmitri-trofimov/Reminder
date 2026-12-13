package me.dmitritrofimov.reminder.wear.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ReminderNotificationChannels
import me.dmitritrofimov.reminder.shared.alarm.ReminderPlatformBridge
import me.dmitritrofimov.reminder.wear.R
import me.dmitritrofimov.reminder.wear.ui.WearMainActivity

class WearPlatformBridge(private val context: Context) : ReminderPlatformBridge {

    private val notificationManager by lazy {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun showGentleNotification(alert: ActiveAlert) {
        val openIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(alert.reminderId),
            Intent(context, WearMainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val doneIntent = WearAlertActionReceiver.createPendingIntent(
            context = context,
            action = WearAlertActionReceiver.ACTION_DISMISS,
            alert = alert,
            requestCode = notificationIdFor(alert.reminderId) + 10_000,
        )
        val snoozeIntent = WearAlertActionReceiver.createPendingIntent(
            context = context,
            action = WearAlertActionReceiver.ACTION_SNOOZE,
            alert = alert,
            requestCode = notificationIdFor(alert.reminderId) + 20_000,
        )

        val notification = NotificationCompat.Builder(context, ReminderNotificationChannels.CHANNEL_GENTLE)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(alert.title)
            .setContentText(alert.notes.ifBlank { context.getString(R.string.level_gentle_short) })
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setLocalOnly(true)
            .setContentIntent(openIntent)
            .addAction(0, context.getString(R.string.action_done), doneIntent)
            .addAction(
                0,
                context.getString(R.string.action_snooze_short, alert.snoozeDurationMinutes),
                snoozeIntent,
            )
            .build()

        notificationManager.notify(notificationIdFor(alert.reminderId), notification)
    }

    override fun cancelGentleNotification(reminderId: String) {
        notificationManager.cancel(notificationIdFor(reminderId))
    }

    override fun startRingingService(alert: ActiveAlert) {
        val intent = WearAlarmRingingService.createStartIntent(context, alert)
        ContextCompat.startForegroundService(context, intent)
    }

    override fun stopRingingService() {
        context.stopService(Intent(context, WearAlarmRingingService::class.java))
    }

    companion object {
        fun notificationIdFor(reminderId: String): Int {
            return 4000 + (reminderId.hashCode() and 0x0FFF)
        }
    }
}
