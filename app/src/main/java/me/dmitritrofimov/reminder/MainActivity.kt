package me.dmitritrofimov.reminder

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.permissions.PermissionChecker
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.ui.MainScreen
import me.dmitritrofimov.reminder.ui.PermissionsSheet
import me.dmitritrofimov.reminder.ui.ReminderEditorDialog
import me.dmitritrofimov.reminder.ui.ReminderFormatters
import me.dmitritrofimov.reminder.ui.TestAlertsSheet
import me.dmitritrofimov.reminder.ui.theme.ReminderTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val graph = ReminderAppGraph.get(applicationContext)

        setContent {
            ReminderTheme {
                val reminders by graph.repository.visibleReminders.collectAsState()
                val scope = rememberCoroutineScope()
                val snackbarHostState = remember { SnackbarHostState() }
                val lifecycleOwner = LocalLifecycleOwner.current

                var permissions by remember { mutableStateOf(PermissionChecker.inspect(this)) }
                var editingReminder by remember { mutableStateOf<Reminder?>(null) }
                var showEditor by remember { mutableStateOf(false) }
                var testSheetSilent by remember { mutableStateOf<Boolean?>(null) }
                var showPermissionsSheet by remember { mutableStateOf(false) }

                val notificationsLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    permissions = PermissionChecker.inspect(this)
                }

                fun refreshLiveState() {
                    permissions = PermissionChecker.inspect(this)
                }

                LaunchedEffect(Unit) {
                    graph.coordinator.initializeAndSync()
                    refreshLiveState()
                }

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            refreshLiveState()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                val requestNotificationsAction: () -> Unit = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationsLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionChecker.openAppDetails(this)
                    }
                }

                fun deleteWithUndo(reminder: Reminder) {
                    scope.launch {
                        val deleted = graph.repository.delete(reminder.id) ?: return@launch
                        snackbarHostState.currentSnackbarData?.dismiss()
                        val result = snackbarHostState.showSnackbar(
                            message = getString(R.string.snackbar_deleted, deleted.title),
                            actionLabel = getString(R.string.action_undo),
                            withDismissAction = true,
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            graph.repository.restore(reminder)
                        }
                    }
                }

                MainScreen(
                    reminders = reminders,
                    permissions = permissions,
                    snackbarHostState = snackbarHostState,
                    onCreateClick = {
                        editingReminder = null
                        showEditor = true
                    },
                    onEditReminder = { reminder ->
                        editingReminder = reminder
                        showEditor = true
                    },
                    onToggleReminder = { reminder, enabled ->
                        scope.launch {
                            graph.repository.setEnabled(reminder.id, enabled)
                        }
                    },
                    onDeleteReminder = ::deleteWithUndo,
                    onOpenSilentPreviewSheet = { testSheetSilent = true },
                    onOpenTestSheet = { testSheetSilent = false },
                    onOpenPermissionsSheet = { showPermissionsSheet = true },
                    onRequestNotifications = requestNotificationsAction,
                    onOpenExactAlarm = { PermissionChecker.openExactAlarmSettings(this) },
                    onOpenFullScreen = { PermissionChecker.openFullScreenIntentSettings(this) },
                    onOpenDnd = { PermissionChecker.openDndAccessSettings(this) },
                    onOpenBattery = { PermissionChecker.openBatteryOptimizationSettings(this) },
                )

                if (showEditor) {
                    ReminderEditorDialog(
                        initial = editingReminder,
                        dndBypassGranted = permissions.dndBypassGranted,
                        onDismiss = { showEditor = false },
                        onSave = { draft ->
                            showEditor = false
                            scope.launch {
                                if (draft.id == null) {
                                    graph.repository.create(
                                        title = draft.title,
                                        notes = draft.notes,
                                        triggerAtEpochMillis = draft.triggerAtEpochMillis,
                                        level = draft.level,
                                        recurrence = draft.recurrence,
                                        snoozeDurationMinutes = draft.snoozeDurationMinutes,
                                    )
                                } else {
                                    graph.repository.update(
                                        id = draft.id,
                                        title = draft.title,
                                        notes = draft.notes,
                                        triggerAtEpochMillis = draft.triggerAtEpochMillis,
                                        level = draft.level,
                                        recurrence = draft.recurrence,
                                        snoozeDurationMinutes = draft.snoozeDurationMinutes,
                                        clearSnooze = true,
                                    )
                                }
                            }
                        },
                        onDelete = { id ->
                            showEditor = false
                            scope.launch {
                                val previous = graph.repository.getById(id) ?: return@launch
                                deleteWithUndo(previous)
                            }
                        },
                    )
                }

                val activeTestSheetSilent = testSheetSilent
                if (activeTestSheetSilent != null) {
                    TestAlertsSheet(
                        silent = activeTestSheetSilent,
                        onDismiss = { testSheetSilent = null },
                        onTriggerTest = { level ->
                            val isSilent = activeTestSheetSilent
                            testSheetSilent = null
                            scope.launch {
                                val title = when (level) {
                                    ReminderLevel.STANDARD -> getString(R.string.test_standard_sample)
                                    ReminderLevel.URGENT -> getString(R.string.test_urgent_sample)
                                    ReminderLevel.CRITICAL -> getString(R.string.test_critical_sample)
                                }
                                graph.coordinator.triggerTestAlert(
                                    level = level,
                                    title = title,
                                    notes = getString(R.string.test_sample_notes),
                                    notifyPeer = true,
                                    silent = isSilent,
                                )
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(
                                    getString(
                                        if (isSilent) {
                                            R.string.snackbar_silent_preview_sent
                                        } else {
                                            R.string.snackbar_test_sent
                                        },
                                        ReminderFormatters.levelShortName(this@MainActivity, level),
                                    ),
                                )
                            }
                        },
                    )
                }

                if (showPermissionsSheet) {
                    PermissionsSheet(
                        state = permissions,
                        onDismiss = { showPermissionsSheet = false },
                        onRequestNotifications = requestNotificationsAction,
                        onOpenExactAlarm = { PermissionChecker.openExactAlarmSettings(this) },
                        onOpenFullScreen = { PermissionChecker.openFullScreenIntentSettings(this) },
                        onOpenDnd = { PermissionChecker.openDndAccessSettings(this) },
                        onOpenBattery = { PermissionChecker.openBatteryOptimizationSettings(this) },
                    )
                }
            }
        }
    }
}
