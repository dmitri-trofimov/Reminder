package me.dmitritrofimov.reminder.permissions

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionChecklistState(
    val notificationsGranted: Boolean,
    val exactAlarmsGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val dndBypassGranted: Boolean,
    val batteryUnrestricted: Boolean,
) {
    /** Core permissions needed for Level 1 & Level 2 to work reliably. */
    val coreReady: Boolean
        get() = notificationsGranted && exactAlarmsGranted && fullScreenIntentGranted

    val allReady: Boolean
        get() = coreReady && dndBypassGranted && batteryUnrestricted

    val missingCoreCount: Int
        get() = listOf(notificationsGranted, exactAlarmsGranted, fullScreenIntentGranted).count { !it }
}

object PermissionChecker {

    fun inspect(context: Context): PermissionChecklistState {
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAlarms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val fullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

        val dndBypass = notificationManager.isNotificationPolicyAccessGranted

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryUnrestricted = powerManager.isIgnoringBatteryOptimizations(context.packageName)

        return PermissionChecklistState(
            notificationsGranted = notifications,
            exactAlarmsGranted = exactAlarms,
            fullScreenIntentGranted = fullScreen,
            dndBypassGranted = dndBypass,
            batteryUnrestricted = batteryUnrestricted,
        )
    }

    fun openExactAlarmSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            launchSafe(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            launchSafe(context, intent)
        } else {
            openAppDetails(context)
        }
    }

    fun openDndAccessSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val detailIntent = Intent(ACTION_NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(detailIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // Fall back to highlighted list screen
            } catch (_: SecurityException) {
                // Fall back to highlighted list screen
            }
        }
        val listIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
            val args = Bundle().apply {
                putString(EXTRA_SETTINGS_FRAGMENT_KEY, context.packageName)
            }
            putExtra(EXTRA_SETTINGS_FRAGMENT_KEY, context.packageName)
            putExtra(EXTRA_SETTINGS_FRAGMENT_ARGS, args)
        }
        launchSafe(context, listIntent)
    }

    @android.annotation.SuppressLint("BatteryLife")
    fun openBatteryOptimizationSettings(context: Context) {
        val directRequest = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(directRequest)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall back to highlighted list screen
        } catch (_: SecurityException) {
            // Fall back to highlighted list screen
        }
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            val args = Bundle().apply {
                putString(EXTRA_SETTINGS_FRAGMENT_KEY, context.packageName)
            }
            putExtra(EXTRA_SETTINGS_FRAGMENT_KEY, context.packageName)
            putExtra(EXTRA_SETTINGS_FRAGMENT_ARGS, args)
        }
        launchSafe(context, intent)
    }

    private const val ACTION_NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS =
        "android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS"
    private const val EXTRA_SETTINGS_FRAGMENT_KEY = ":settings:fragment_args_key"
    private const val EXTRA_SETTINGS_FRAGMENT_ARGS = ":settings:show_fragment_args"

    fun openAppDetails(context: Context) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        launchSafe(context, intent)
    }

    private fun launchSafe(context: Context, intent: Intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            runCatching {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }
}
