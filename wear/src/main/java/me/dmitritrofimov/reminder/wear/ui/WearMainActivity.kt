package me.dmitritrofimov.reminder.wear.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.foundation.lazy.TransformingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberTransformingLazyColumnState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TitleCard
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.wear.R
import me.dmitritrofimov.reminder.wear.WearAppGraph
import me.dmitritrofimov.reminder.wear.ui.theme.ReminderWearTheme

class WearMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val graph = WearAppGraph.get(applicationContext)

        setContent {
            ReminderWearTheme {
                val reminders by graph.repository.visibleReminders.collectAsState()
                val scope = rememberCoroutineScope()
                val lifecycleOwner = LocalLifecycleOwner.current

                var selectedReminderId by remember { mutableStateOf<String?>(null) }
                var notificationsGranted by remember { mutableStateOf(hasNotificationsPermission()) }
                var dndGranted by remember { mutableStateOf(hasDndPermission()) }

                val notifLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    notificationsGranted = hasNotificationsPermission()
                }

                LaunchedEffect(Unit) {
                    graph.coordinator.initializeAndSync()
                    graph.coordinator.requestPeerSync()
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            notificationsGranted = hasNotificationsPermission()
                            dndGranted = hasDndPermission()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val selected = remember(reminders, selectedReminderId) {
                    reminders.firstOrNull { it.id == selectedReminderId }
                }

                AppScaffold {
                    if (selected != null) {
                        WearReminderDetailScreen(
                            reminder = selected,
                            onBack = { selectedReminderId = null },
                            onToggleEnabled = { enabled ->
                                scope.launch {
                                    graph.repository.setEnabled(selected.id, enabled)
                                }
                            },
                            onDelete = {
                                scope.launch {
                                    graph.repository.delete(selected.id)
                                    selectedReminderId = null
                                }
                            },
                        )
                    } else {
                        WearRemindersListScreen(
                            reminders = reminders,
                            notificationsGranted = notificationsGranted,
                            dndGranted = dndGranted,
                            onSelectReminder = { selectedReminderId = it.id },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            onOpenDndSettings = {
                                openWatchDndAccessSettings()
                            },
                            onSync = {
                                scope.launch {
                                    graph.coordinator.initializeAndSync()
                                    graph.coordinator.requestPeerSync()
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    private fun hasNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasDndPermission(): Boolean {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return nm.isNotificationPolicyAccessGranted
    }

    private fun openWatchDndAccessSettings() {
        val detailIntent = Intent("android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS").apply {
            data = Uri.fromParts("package", packageName, null)
        }
        try {
            startActivity(detailIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to highlighted list
        } catch (_: SecurityException) {
            // Fall through to highlighted list
        }
        runCatching {
            val args = Bundle().apply {
                putString(":settings:fragment_args_key", packageName)
            }
            val listIntent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).apply {
                putExtra(":settings:fragment_args_key", packageName)
                putExtra(":settings:show_fragment_args", args)
            }
            startActivity(listIntent)
        }
    }
}

@Composable
private fun WearRemindersListScreen(
    reminders: List<Reminder>,
    notificationsGranted: Boolean,
    dndGranted: Boolean,
    onSelectReminder: (Reminder) -> Unit,
    onRequestNotifications: () -> Unit,
    onOpenDndSettings: () -> Unit,
    onSync: () -> Unit,
) {
    val listState = rememberTransformingLazyColumnState()
    val upcoming = remember(reminders) { reminders.filter { it.enabled } }
    val paused = remember(reminders) { reminders.filter { !it.enabled } }

    ScreenScaffold(scrollState = listState) {
        TransformingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "header") {
                ListHeader {
                    Text(
                        text = stringResource(R.string.title_reminders),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }

            if (!notificationsGranted) {
                item(key = "perm_notif") {
                    Button(
                        onClick = onRequestNotifications,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null) },
                        label = { Text(stringResource(R.string.action_enable_notifications)) },
                    )
                }
            }

            if (!dndGranted) {
                item(key = "perm_dnd") {
                    FilledTonalButton(
                        onClick = onOpenDndSettings,
                        modifier = Modifier.fillMaxWidth(),
                        icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
                        label = { Text(stringResource(R.string.action_enable_dnd)) },
                    )
                }
            }

            if (reminders.isEmpty()) {
                item(key = "empty") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.empty_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                items(items = upcoming, key = { it.id }) { reminder ->
                    WearReminderCard(
                        reminder = reminder,
                        onClick = { onSelectReminder(reminder) },
                    )
                }

                if (paused.isNotEmpty()) {
                    item(key = "paused_header") {
                        ListHeader {
                            Text(
                                text = stringResource(R.string.section_paused),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(items = paused, key = { it.id }) { reminder ->
                        WearReminderCard(
                            reminder = reminder,
                            onClick = { onSelectReminder(reminder) },
                        )
                    }
                }
            }

            item(key = "sync_btn") {
                FilledTonalButton(
                    onClick = onSync,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
                    label = { Text(stringResource(R.string.action_sync)) },
                )
            }
        }
    }
}

@Composable
private fun WearReminderCard(
    reminder: Reminder,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val displayAt = reminder.snoozedUntilEpochMillis ?: reminder.triggerAtEpochMillis
    val levelIcon = when (reminder.level) {
        ReminderLevel.GENTLE -> Icons.Rounded.Notifications
        ReminderLevel.ALARM -> Icons.Rounded.Alarm
        ReminderLevel.CRITICAL -> Icons.Rounded.Warning
    }
    val levelTint = when (reminder.level) {
        ReminderLevel.GENTLE -> MaterialTheme.colorScheme.secondary
        ReminderLevel.ALARM -> MaterialTheme.colorScheme.primary
        ReminderLevel.CRITICAL -> MaterialTheme.colorScheme.error
    }

    TitleCard(
        onClick = onClick,
        time = {
            Text(
                text = formatWearTime(displayAt),
                color = levelTint,
                fontWeight = FontWeight.Bold,
            )
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = levelIcon,
                    contentDescription = null,
                    tint = levelTint,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = reminder.title,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        subtitle = {
            Text(
                text = "${formatWearDate(reminder.triggerAtEpochMillis)} · ${formatWearLevel(context, reminder.level)}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun WearReminderDetailScreen(
    reminder: Reminder,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberTransformingLazyColumnState()
    var confirmDelete by remember(reminder.id) { mutableStateOf(false) }

    ScreenScaffold(scrollState = listState) {
        TransformingLazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "detail_header") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = formatWearTime(reminder.snoozedUntilEpochMillis ?: reminder.triggerAtEpochMillis),
                        style = MaterialTheme.typography.displaySmall,
                        color = if (reminder.level == ReminderLevel.CRITICAL) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "${formatWearDate(reminder.triggerAtEpochMillis)} · ${formatWearRecurrence(context, reminder.recurrence.frequency)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (reminder.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = reminder.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            item(key = "toggle") {
                SwitchButton(
                    checked = reminder.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.action_enabled)) },
                )
            }

            item(key = "delete") {
                if (!confirmDelete) {
                    Button(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        label = { Text(stringResource(R.string.action_delete)) },
                    )
                } else {
                    Button(
                        onClick = onDelete,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        icon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                        label = { Text(stringResource(R.string.action_confirm_delete)) },
                    )
                }
            }

            item(key = "back") {
                FilledTonalButton(
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null) },
                    label = { Text(stringResource(R.string.action_back)) },
                )
            }
        }
    }
}

private val wearTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val wearDateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())

private fun formatWearTime(epochMillis: Long): String {
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(wearTimeFormatter)
}

private fun formatWearDate(epochMillis: Long): String {
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(wearDateFormatter)
}

private fun formatWearLevel(context: Context, level: ReminderLevel): String {
    return when (level) {
        ReminderLevel.GENTLE -> context.getString(R.string.level_gentle_short)
        ReminderLevel.ALARM -> context.getString(R.string.level_alarm_short)
        ReminderLevel.CRITICAL -> context.getString(R.string.level_critical_short)
    }
}

private fun formatWearRecurrence(context: Context, frequency: RecurrenceFrequency): String {
    return when (frequency) {
        RecurrenceFrequency.NONE -> context.getString(R.string.recurrence_none)
        RecurrenceFrequency.DAILY -> context.getString(R.string.recurrence_daily)
        RecurrenceFrequency.WEEKLY -> context.getString(R.string.recurrence_weekly)
        RecurrenceFrequency.MONTHLY -> context.getString(R.string.recurrence_monthly)
        RecurrenceFrequency.YEARLY -> context.getString(R.string.recurrence_yearly)
    }
}
