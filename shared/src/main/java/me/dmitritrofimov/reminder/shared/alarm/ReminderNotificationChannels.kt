package me.dmitritrofimov.reminder.shared.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager

object ReminderNotificationChannels {
    const val CHANNEL_STANDARD = "reminder_standard_v1"
    const val CHANNEL_URGENT = "reminder_urgent_v1"
    const val CHANNEL_ALARM_ONGOING = "reminder_alarm_ongoing_v1"
    const val CHANNEL_CRITICAL = "reminder_critical_v1"
    const val CHANNEL_MISSED = "reminder_missed_v1"

    private const val LEGACY_CHANNEL_GENTLE = "reminder_gentle_v1"
    private const val LEGACY_CHANNEL_ALARM = "reminder_alarm_v1"

    fun ensureCreated(
        context: Context,
        standardName: String,
        standardDesc: String,
        urgentName: String,
        urgentDesc: String,
        alarmOngoingName: String,
        alarmOngoingDesc: String,
        criticalName: String,
        criticalDesc: String,
        missedName: String,
        missedDesc: String,
    ) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        nm.deleteNotificationChannel(LEGACY_CHANNEL_GENTLE)
        nm.deleteNotificationChannel(LEGACY_CHANNEL_ALARM)

        val standard = NotificationChannel(
            CHANNEL_STANDARD,
            standardName,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = standardDesc
            enableVibration(true)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        // Audio & vibration for URGENT and CRITICAL are played by AlarmPlaybackController
        // so the channel itself is silent while keeping IMPORTANCE_HIGH for full-screen intent.
        val urgent = NotificationChannel(
            CHANNEL_URGENT,
            urgentName,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = urgentDesc
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val alarmOngoing = NotificationChannel(
            CHANNEL_ALARM_ONGOING,
            alarmOngoingName,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = alarmOngoingDesc
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val critical = NotificationChannel(
            CHANNEL_CRITICAL,
            criticalName,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = criticalDesc
            setSound(null, null)
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val missed = NotificationChannel(
            CHANNEL_MISSED,
            missedName,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = missedDesc
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        nm.createNotificationChannels(listOf(standard, urgent, alarmOngoing, critical, missed))
    }
}
