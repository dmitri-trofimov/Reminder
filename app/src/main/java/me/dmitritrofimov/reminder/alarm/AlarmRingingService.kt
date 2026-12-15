package me.dmitritrofimov.reminder.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.ReminderAppGraph
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlertHolder
import me.dmitritrofimov.reminder.shared.alarm.AlarmPlaybackController
import me.dmitritrofimov.reminder.shared.alarm.ReminderNotificationChannels
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.ui.AlarmRingingActivity

class AlarmRingingService : Service() {

    private lateinit var playback: AlarmPlaybackController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timeoutJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var currentAlert: ActiveAlert? = null

    override fun onCreate() {
        super.onCreate()
        playback = AlarmPlaybackController(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SILENCE_HEADS_UP) {
            val active = currentAlert
            if (active == null) {
                stopSelf()
                return START_NOT_STICKY
            }
            if (active.level == ReminderLevel.URGENT || active.level == ReminderLevel.CRITICAL) {
                val quietNotification = buildRingingNotification(active, silentOngoing = true)
                startForegroundCompat(NOTIFICATION_ID_ONGOING, quietNotification)
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.cancel(NOTIFICATION_ID_RINGING)
            }
            return START_NOT_STICKY
        }

        val alert = intent?.let { extractAlert(it) } ?: ActiveAlertHolder.activeAlert.value
        if (alert == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        currentAlert = alert
        ActiveAlertHolder.setActive(alert)
        acquireWakeLock()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val isInAppTest = alert.isTest &&
            (alert.level == ReminderLevel.URGENT || alert.level == ReminderLevel.CRITICAL)

        if (isInAppTest) {
            // Test launched directly from the in-app sheet: open full-screen immediately on quiet channel (no heads-up banner)
            val quietNotification = buildRingingNotification(alert, silentOngoing = true)
            startForegroundCompat(NOTIFICATION_ID_ONGOING, quietNotification)
            nm.cancel(NOTIFICATION_ID_RINGING)
        } else {
            val ringingNotification = buildRingingNotification(alert, silentOngoing = false)
            startForegroundCompat(NOTIFICATION_ID_RINGING, ringingNotification)
            nm.cancel(NOTIFICATION_ID_ONGOING)
        }

        if (alert.silent) {
            playback.stop()
        } else {
            playback.start(alert.level)
        }

        // Presentation pattern:
        // - Locked / screen off: system promotes fullScreenIntent automatically without a heads-up banner.
        // - Unlocked in another app: Level 2 shows a compact heads-up banner (tapping opens full-screen and clears banner);
        //   Level 3 opens full-screen directly and AlarmRingingActivity.onResume() immediately replaces the banner with the silent ongoing shade entry.
        // - In-app test (Level 2 or 3): open full-screen directly on the quiet ongoing channel (zero heads-up banner).
        if (isInAppTest || alert.level == ReminderLevel.CRITICAL) {
            runCatching {
                startActivity(AlarmRingingActivity.createIntent(this, alert))
            }
        }

        scheduleSafetyTimeout(alert)
        return START_NOT_STICKY
    }

    private fun buildRingingNotification(
        alert: ActiveAlert,
        silentOngoing: Boolean,
    ): android.app.Notification {
        val channelId = when {
            silentOngoing -> ReminderNotificationChannels.CHANNEL_ALARM_ONGOING
            alert.level == ReminderLevel.CRITICAL -> ReminderNotificationChannels.CHANNEL_CRITICAL
            else -> ReminderNotificationChannels.CHANNEL_URGENT
        }

        val fullScreenIntent = PendingIntent.getActivity(
            this,
            REQ_FULL_SCREEN,
            AlarmRingingActivity.createIntent(this, alert),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = AlertActionReceiver.createPendingIntent(
            context = this,
            action = AlertActionReceiver.ACTION_SNOOZE,
            alert = alert,
            requestCode = REQ_SNOOZE,
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(alert.title)
            .setContentText(alert.notes.ifBlank { getString(R.string.ringing_notification_text) })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (silentOngoing) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setLocalOnly(true)
            .setSilent(silentOngoing)
            .setContentIntent(fullScreenIntent)
            .addAction(
                0,
                getString(R.string.action_snooze_minutes, alert.snoozeDurationMinutes),
                snoozeIntent,
            )

        if (!silentOngoing) {
            builder.setFullScreenIntent(fullScreenIntent, true)
        }

        // Level 2 allows one-tap Dismiss in the notification; Level 3 forces opening the hold-to-dismiss UI.
        if (alert.level != ReminderLevel.CRITICAL) {
            val dismissIntent = AlertActionReceiver.createPendingIntent(
                context = this,
                action = AlertActionReceiver.ACTION_DISMISS,
                alert = alert,
                requestCode = REQ_DISMISS,
            )
            builder.addAction(0, getString(R.string.action_dismiss), dismissIntent)
        }

        return builder.build()
    }

    private fun startForegroundCompat(notificationId: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            )
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun scheduleSafetyTimeout(alert: ActiveAlert) {
        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            delay(AUTO_TIMEOUT_MILLIS)
            playback.stop()
            postMissedNotification(alert)
            ReminderAppGraph.get(applicationContext).coordinator.userDismiss(
                reminderId = alert.reminderId,
                instanceId = alert.instanceId,
                firedAtEpochMillis = alert.triggerAtEpochMillis,
                isTest = alert.isTest,
            )
            stopSelf()
        }
    }

    private fun postMissedNotification(alert: ActiveAlert) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, ReminderNotificationChannels.CHANNEL_MISSED)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(getString(R.string.missed_reminder_title, alert.title))
            .setContentText(getString(R.string.missed_reminder_body))
            .setAutoCancel(true)
            .build()
        nm.notify(PhonePlatformBridge.notificationIdFor(alert.reminderId) + 5000, notification)
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Reminder:AlarmRingingLock").apply {
            setReferenceCounted(false)
            acquire(AUTO_TIMEOUT_MILLIS + 30_000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            runCatching { if (wl.isHeld) wl.release() }
        }
        wakeLock = null
    }

    override fun onDestroy() {
        currentAlert = null
        timeoutJob?.cancel()
        playback.stop()
        releaseWakeLock()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_RINGING)
        nm.cancel(NOTIFICATION_ID_ONGOING)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_SILENCE_HEADS_UP = "me.dmitritrofimov.reminder.ACTION_SILENCE_HEADS_UP"
        private const val NOTIFICATION_ID_RINGING = 2001
        private const val NOTIFICATION_ID_ONGOING = 2002
        private const val REQ_FULL_SCREEN = 2010
        private const val REQ_DISMISS = 2011
        private const val REQ_SNOOZE = 2012
        private const val AUTO_TIMEOUT_MILLIS = 10L * 60L * 1000L

        fun createSilenceHeadsUpIntent(context: Context): Intent {
            return Intent(context, AlarmRingingService::class.java).apply {
                action = ACTION_SILENCE_HEADS_UP
            }
        }

        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_INSTANCE_ID = "extra_instance_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_NOTES = "extra_notes"
        const val EXTRA_LEVEL = "extra_level"
        const val EXTRA_TRIGGER_AT = "extra_trigger_at"
        const val EXTRA_SNOOZE_MIN = "extra_snooze_min"
        const val EXTRA_SNOOZED_FROM = "extra_snoozed_from"
        const val EXTRA_IS_TEST = "extra_is_test"
        const val EXTRA_SILENT = "extra_silent"

        fun createStartIntent(context: Context, alert: ActiveAlert): Intent {
            return Intent(context, AlarmRingingService::class.java).apply {
                putExtra(EXTRA_REMINDER_ID, alert.reminderId)
                putExtra(EXTRA_INSTANCE_ID, alert.instanceId)
                putExtra(EXTRA_TITLE, alert.title)
                putExtra(EXTRA_NOTES, alert.notes)
                putExtra(EXTRA_LEVEL, alert.level.name)
                putExtra(EXTRA_TRIGGER_AT, alert.triggerAtEpochMillis)
                putExtra(EXTRA_SNOOZE_MIN, alert.snoozeDurationMinutes)
                alert.snoozedFromEpochMillis?.let { putExtra(EXTRA_SNOOZED_FROM, it) }
                putExtra(EXTRA_IS_TEST, alert.isTest)
                putExtra(EXTRA_SILENT, alert.silent)
            }
        }

        fun extractAlert(intent: Intent): ActiveAlert? {
            val id = intent.getStringExtra(EXTRA_REMINDER_ID) ?: return null
            val instanceId = intent.getStringExtra(EXTRA_INSTANCE_ID) ?: return null
            val title = intent.getStringExtra(EXTRA_TITLE) ?: return null
            val notes = intent.getStringExtra(EXTRA_NOTES).orEmpty()
            val level = ReminderLevel.parseFlexible(intent.getStringExtra(EXTRA_LEVEL)) ?: ReminderLevel.URGENT
            val triggerAt = intent.getLongExtra(EXTRA_TRIGGER_AT, System.currentTimeMillis())
            val snoozeMin = intent.getIntExtra(EXTRA_SNOOZE_MIN, Reminder.DEFAULT_SNOOZE_MINUTES)
            val snoozedFrom = if (intent.hasExtra(EXTRA_SNOOZED_FROM)) {
                intent.getLongExtra(EXTRA_SNOOZED_FROM, -1L).takeIf { it > 0L }
            } else {
                null
            }
            val isTest = intent.getBooleanExtra(EXTRA_IS_TEST, false)
            val silent = intent.getBooleanExtra(EXTRA_SILENT, false)
            return ActiveAlert(
                reminderId = id,
                instanceId = instanceId,
                title = title,
                notes = notes,
                level = level,
                triggerAtEpochMillis = triggerAt,
                snoozeDurationMinutes = snoozeMin,
                snoozedFromEpochMillis = snoozedFrom,
                isTest = isTest,
                silent = silent,
            )
        }
    }
}
