package me.dmitritrofimov.reminder.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import me.dmitritrofimov.reminder.MainActivity
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ReminderNotificationChannels
import me.dmitritrofimov.reminder.shared.alarm.ReminderPlatformBridge

class PhonePlatformBridge(private val context: Context) : ReminderPlatformBridge {

    private val notificationManager by lazy {
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    }

    override fun showStandardNotification(alert: ActiveAlert) {
        val openIntent = PendingIntent.getActivity(
            context,
            notificationIdFor(alert.reminderId),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val doneIntent = AlertActionReceiver.createPendingIntent(
            context = context,
            action = AlertActionReceiver.ACTION_DISMISS,
            alert = alert,
            requestCode = notificationIdFor(alert.reminderId) + 10_000,
        )
        val snoozeIntent = AlertActionReceiver.createPendingIntent(
            context = context,
            action = AlertActionReceiver.ACTION_SNOOZE,
            alert = alert,
            requestCode = notificationIdFor(alert.reminderId) + 20_000,
        )

        val channelId = if (alert.silent) {
            // CHANNEL_URGENT is IMPORTANCE_HIGH with sound=null and vibration=false, so heads-up UI works silently
            ReminderNotificationChannels.CHANNEL_URGENT
        } else {
            ReminderNotificationChannels.CHANNEL_STANDARD
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(alert.title)
            .setContentText(alert.notes.ifBlank { context.getString(R.string.level_standard_short) })
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .setLocalOnly(true) // Watch displays its own synced Wear notification
            .setSilent(alert.silent)
            .setContentIntent(openIntent)
            .addAction(0, context.getString(R.string.action_done), doneIntent)
            .addAction(
                0,
                context.getString(R.string.action_snooze_minutes, alert.snoozeDurationMinutes),
                snoozeIntent,
            )
            .build()

        notificationManager.notify(notificationIdFor(alert.reminderId), notification)
    }

    override fun cancelStandardNotification(reminderId: String) {
        notificationManager.cancel(notificationIdFor(reminderId))
    }

    override fun startRingingService(alert: ActiveAlert) {
        val intent = AlarmRingingService.createStartIntent(context, alert)
        ContextCompat.startForegroundService(context, intent)
    }

    override fun stopRingingService() {
        context.stopService(Intent(context, AlarmRingingService::class.java))
    }

    companion object {
        fun notificationIdFor(reminderId: String): Int {
            return 3000 + (reminderId.hashCode() and 0x0FFF)
        }
    }
}
