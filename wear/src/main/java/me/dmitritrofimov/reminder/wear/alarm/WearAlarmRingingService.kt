package me.dmitritrofimov.reminder.wear.alarm

import android.app.ActivityOptions
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlert
import me.dmitritrofimov.reminder.shared.alarm.ActiveAlertHolder
import me.dmitritrofimov.reminder.shared.alarm.AlarmPlaybackController
import me.dmitritrofimov.reminder.shared.alarm.ReminderNotificationChannels
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.wear.R
import me.dmitritrofimov.reminder.wear.WearAppGraph
import me.dmitritrofimov.reminder.wear.ui.WearRingingActivity

class WearAlarmRingingService : Service() {

    private lateinit var playback: AlarmPlaybackController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timeoutJob: Job? = null
    private var playbackJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var currentAlert: ActiveAlert? = null
    private val destroyed = AtomicBoolean(false)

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
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID_ONGOING,
                    quietNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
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

        val ringingIntent = WearRingingActivity.createIntent(this, alert)
        val notification = buildRingingNotification(alert, silentOngoing = false)

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID_RINGING,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIFICATION_ID_ONGOING)

        val canFsi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm.canUseFullScreenIntent()
        } else {
            true
        }
        Log.i(TAG, "Starting WearRingingActivity (canFsi=$canFsi)")
        runCatching {
            startActivity(ringingIntent)
        }.onFailure { err ->
            Log.w(TAG, "Direct startActivity(WearRingingActivity) blocked; relying on fullScreenIntent", err)
        }

        // Watch audio policy:
        // - Silent preview: skip all audio and vibration.
        // - Level 2 (URGENT): vibration only (avoids phone+watch speaker echo).
        // - Level 3 (CRITICAL): vibration only when phone is nearby over Bluetooth; play alarm sound on watch as a fallback when phone is disconnected.
        playbackJob?.cancel()
        if (alert.silent) {
            playback.stop()
        } else {
            playbackJob = serviceScope.launch(Dispatchers.IO) {
                if (destroyed.get()) return@launch
                val playAudio = if (alert.level == ReminderLevel.CRITICAL) {
                    val phoneNearby = withTimeoutOrNull(NEARBY_CHECK_TIMEOUT_MS) {
                        WearAppGraph.get(applicationContext).wearClient.hasNearbyConnectedPeer()
                    } ?: false
                    Log.i(TAG, "Watch Critical playback: phoneNearby=$phoneNearby, playAudio=${!phoneNearby}")
                    !phoneNearby
                } else {
                    false
                }
                if (!destroyed.get()) {
                    playback.start(alert.level, playAudio = playAudio)
                }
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

        val ringingIntent = WearRingingActivity.createIntent(this, alert)
        val fullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentCreatorBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
                .toBundle()
            PendingIntent.getActivity(
                this,
                REQ_FULL_SCREEN,
                ringingIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                opts,
            )
        } else {
            PendingIntent.getActivity(
                this,
                REQ_FULL_SCREEN,
                ringingIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val snoozeIntent = WearAlertActionReceiver.createPendingIntent(
            context = this,
            action = WearAlertActionReceiver.ACTION_SNOOZE,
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
                getString(R.string.action_snooze_short, alert.snoozeDurationMinutes),
                snoozeIntent,
            )

        if (!silentOngoing) {
            builder.setFullScreenIntent(fullScreenIntent, true)
        }

        if (alert.level != ReminderLevel.CRITICAL) {
            val dismissIntent = WearAlertActionReceiver.createPendingIntent(
                context = this,
                action = WearAlertActionReceiver.ACTION_DISMISS,
                alert = alert,
                requestCode = REQ_DISMISS,
            )
            builder.addAction(0, getString(R.string.action_dismiss), dismissIntent)
        }

        return builder.build()
    }

    private fun scheduleSafetyTimeout(alert: ActiveAlert) {
        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            delay(AUTO_TIMEOUT_MILLIS)
            playback.stop()
            postMissedNotification(alert)
            WearAppGraph.get(applicationContext).coordinator.userDismiss(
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
        nm.notify(WearPlatformBridge.notificationIdFor(alert.reminderId) + 5000, notification)
    }

    private fun acquireWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReminderWear:AlarmRingingLock").apply {
            setReferenceCounted(false)
            acquire(AUTO_TIMEOUT_MILLIS + 30_000L)
        }
        @Suppress("DEPRECATION")
        screenWakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "ReminderWear:ScreenWakeLock",
        ).apply {
            setReferenceCounted(false)
            acquire(3_000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { wl ->
            runCatching { if (wl.isHeld) wl.release() }
        }
        wakeLock = null
        screenWakeLock?.let { wl ->
            runCatching { if (wl.isHeld) wl.release() }
        }
        screenWakeLock = null
    }

    override fun onDestroy() {
        currentAlert = null
        destroyed.set(true)
        playbackJob?.cancel()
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
        private const val TAG = "ReminderWearAlarm"
        private const val ACTION_SILENCE_HEADS_UP = "me.dmitritrofimov.reminder.wear.ACTION_SILENCE_HEADS_UP"
        private const val NOTIFICATION_ID_RINGING = 2501
        private const val NOTIFICATION_ID_ONGOING = 2502
        private const val REQ_FULL_SCREEN = 2510
        private const val REQ_DISMISS = 2511
        private const val REQ_SNOOZE = 2512
        private const val AUTO_TIMEOUT_MILLIS = 10L * 60L * 1000L
        private const val NEARBY_CHECK_TIMEOUT_MS = 350L

        fun createSilenceHeadsUpIntent(context: Context): Intent {
            return Intent(context, WearAlarmRingingService::class.java).apply {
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
            return Intent(context, WearAlarmRingingService::class.java).apply {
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
