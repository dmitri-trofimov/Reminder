package me.dmitritrofimov.reminder.ui

import android.text.format.DateFormat
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel
import me.dmitritrofimov.reminder.ui.theme.ExpressiveMotion
import me.dmitritrofimov.reminder.ui.theme.ExpressiveTypography

data class ReminderDraft(
    val id: String?,
    val title: String,
    val notes: String,
    val triggerAtEpochMillis: Long,
    val level: ReminderLevel,
    val recurrence: RecurrenceRule,
    val snoozeDurationMinutes: Int,
)

/**
 * M3 Expressive Full-Screen Dialog on compact windows (and centered 560dp modal dialog on
 * medium/expanded breakpoints) for creating and editing reminders.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderEditorDialog(
    initial: Reminder?,
    dndBypassGranted: Boolean,
    onDismiss: () -> Unit,
    onSave: (ReminderDraft) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val isExpandedWidth = configuration.screenWidthDp >= 600
    val zone = remember { ZoneId.systemDefault() }
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    val initialZdt = remember(initial) {
        if (initial != null) {
            Instant.ofEpochMilli(initial.triggerAtEpochMillis).atZone(zone)
        } else {
            ZonedDateTime.now(zone).plusMinutes(15).withSecond(0).withNano(0)
        }
    }
    val initialTitle = remember(initial) { initial?.title.orEmpty() }
    val initialNotes = remember(initial) { initial?.notes.orEmpty() }
    val initialDate = remember(initialZdt) { initialZdt.toLocalDate() }
    val initialTime = remember(initialZdt) { initialZdt.toLocalTime().withSecond(0).withNano(0) }
    val initialLevel = remember(initial) { initial?.level ?: ReminderLevel.URGENT }
    val initialFrequency = remember(initial) {
        initial?.recurrence?.frequency ?: RecurrenceFrequency.NONE
    }
    val initialWeeklyDays = remember(initial, initialZdt) {
        initial?.recurrence?.daysOfWeek?.takeIf { it.isNotEmpty() }
            ?: setOf(initialZdt.dayOfWeek.value)
    }
    val initialSnooze = remember(initial) {
        initial?.snoozeDurationMinutes ?: Reminder.DEFAULT_SNOOZE_MINUTES
    }

    var title by remember { mutableStateOf(initialTitle) }
    var notes by remember { mutableStateOf(initialNotes) }
    var selectedDate by remember { mutableStateOf(initialDate) }
    var selectedTime by remember { mutableStateOf(initialTime) }
    var level by remember { mutableStateOf(initialLevel) }
    var frequency by remember { mutableStateOf(initialFrequency) }
    var weeklyDays by remember { mutableStateOf(initialWeeklyDays) }
    var snoozeMinutes by remember { mutableIntStateOf(initialSnooze) }
    var titleError by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    val triggerMillis = remember(selectedDate, selectedTime) {
        ZonedDateTime.of(selectedDate, selectedTime, zone).toInstant().toEpochMilli()
    }

    val hasUnsavedChanges = title != initialTitle ||
        notes != initialNotes ||
        selectedDate != initialDate ||
        selectedTime != initialTime ||
        level != initialLevel ||
        frequency != initialFrequency ||
        (frequency == RecurrenceFrequency.WEEKLY && weeklyDays != initialWeeklyDays) ||
        snoozeMinutes != initialSnooze

    fun requestClose() {
        if (hasUnsavedChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    fun submitSave() {
        if (title.isBlank()) {
            titleError = true
            scope.launch { scrollState.animateScrollTo(0) }
            return
        }
        val rule = when (frequency) {
            RecurrenceFrequency.WEEKLY -> RecurrenceRule(
                frequency = RecurrenceFrequency.WEEKLY,
                daysOfWeek = weeklyDays,
            )
            RecurrenceFrequency.MONTHLY, RecurrenceFrequency.YEARLY -> RecurrenceRule(
                frequency = frequency,
                anchorDayOfMonth = selectedDate.dayOfMonth,
            )
            else -> RecurrenceRule(frequency = frequency)
        }
        onSave(
            ReminderDraft(
                id = initial?.id,
                title = title.trim(),
                notes = notes.trim(),
                triggerAtEpochMillis = triggerMillis,
                level = level,
                recurrence = rule,
                snoozeDurationMinutes = snoozeMinutes,
            ),
        )
    }

    Dialog(
        onDismissRequest = ::requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogView = LocalView.current
        val darkTheme = isSystemInDarkTheme()
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            if (!isExpandedWidth) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            }
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            WindowCompat.getInsetsController(window, dialogView).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }

        val dialogContainerModifier = if (isExpandedWidth) {
            Modifier
                .padding(24.dp)
                .widthIn(max = 560.dp)
                .heightIn(max = 820.dp)
                .clip(RoundedCornerShape(28.dp))
        } else {
            Modifier.fillMaxSize()
        }

        Surface(
            modifier = dialogContainerModifier,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = if (isExpandedWidth) 6.dp else 0.dp,
            shape = if (isExpandedWidth) RoundedCornerShape(28.dp) else RoundedCornerShape(0.dp),
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = if (isExpandedWidth) {
                    WindowInsets(0)
                } else {
                    ScaffoldDefaults.contentWindowInsets
                },
                topBar = {
                    val saveInteraction = remember { MutableInteractionSource() }
                    val savePressed by saveInteraction.collectIsPressedAsState()
                    val saveCorner by animateDpAsState(
                        targetValue = if (savePressed) 8.dp else 20.dp,
                        animationSpec = ExpressiveMotion.fastSpatial(),
                        label = "saveButtonCorner",
                    )

                    Column {
                        TopAppBar(
                            windowInsets = if (isExpandedWidth) {
                                WindowInsets(0)
                            } else {
                                TopAppBarDefaults.windowInsets
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                            navigationIcon = {
                                IconButton(onClick = ::requestClose) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = stringResource(R.string.cd_close),
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = stringResource(
                                        if (initial == null) R.string.editor_new_title else R.string.editor_edit_title,
                                    ),
                                    style = ExpressiveTypography.titleLargeEmphasized(MaterialTheme.typography),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            actions = {
                                if (initial != null && onDelete != null) {
                                    IconButton(onClick = { onDelete(initial.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_reminder),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                Button(
                                    onClick = ::submitSave,
                                    interactionSource = saveInteraction,
                                    shape = RoundedCornerShape(saveCorner),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .padding(end = 12.dp)
                                        .heightIn(min = 40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(ButtonDefaults.IconSize),
                                    )
                                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                    Text(
                                        text = stringResource(R.string.action_save),
                                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                                    )
                                }
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding()
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // 1. Title & Notes
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = {
                                title = it
                                if (titleError && it.isNotBlank()) titleError = false
                            },
                            label = { Text(stringResource(R.string.field_title_label)) },
                            placeholder = { Text(stringResource(R.string.field_title_placeholder)) },
                            singleLine = true,
                            isError = titleError,
                            trailingIcon = if (titleError) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Error,
                                        contentDescription = stringResource(R.string.cd_error),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            } else {
                                null
                            },
                            supportingText = {
                                Text(
                                    text = stringResource(
                                        if (titleError) R.string.error_title_required else R.string.field_required_hint,
                                    ),
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(stringResource(R.string.field_notes_label)) },
                            minLines = 1,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // 2. When (Hero Time + Date tiles + SuggestionChip presets)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorSectionLabel(text = stringResource(R.string.field_when_label))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                onClick = { showTimePicker = true },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 76.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.field_time_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                        Text(
                                            text = ReminderFormatters.formatTime(context, triggerMillis, zone),
                                            style = ExpressiveTypography.headlineMediumClockEmphasized(
                                                MaterialTheme.typography,
                                            ),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.AccessTime,
                                        contentDescription = stringResource(R.string.action_pick_time),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }

                            Surface(
                                onClick = { showDatePicker = true },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 76.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.field_date_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = ReminderFormatters.formatDate(triggerMillis, zone),
                                            style = ExpressiveTypography.titleMediumEmphasized(MaterialTheme.typography),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarToday,
                                        contentDescription = stringResource(R.string.action_pick_date),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SuggestionChip(
                                onClick = {
                                    val t = ZonedDateTime.now(zone).plusMinutes(5).withSecond(0).withNano(0)
                                    selectedDate = t.toLocalDate()
                                    selectedTime = t.toLocalTime()
                                },
                                label = { Text(stringResource(R.string.preset_in_5m)) },
                            )
                            SuggestionChip(
                                onClick = {
                                    val t = ZonedDateTime.now(zone).plusMinutes(15).withSecond(0).withNano(0)
                                    selectedDate = t.toLocalDate()
                                    selectedTime = t.toLocalTime()
                                },
                                label = { Text(stringResource(R.string.preset_in_15m)) },
                            )
                            SuggestionChip(
                                onClick = {
                                    val t = ZonedDateTime.now(zone).plusHours(1).withSecond(0).withNano(0)
                                    selectedDate = t.toLocalDate()
                                    selectedTime = t.toLocalTime()
                                },
                                label = { Text(stringResource(R.string.preset_in_1h)) },
                            )
                            SuggestionChip(
                                onClick = {
                                    val tomorrow = LocalDate.now(zone).plusDays(1)
                                    selectedDate = tomorrow
                                    selectedTime = LocalTime.of(9, 0)
                                },
                                label = { Text(stringResource(R.string.preset_tomorrow_9am)) },
                            )
                        }
                    }

                    // 3. Alert Intensity (M3 Expressive Segmented List)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorSectionLabel(text = stringResource(R.string.field_level_label))

                        Column(
                            modifier = Modifier.selectableGroup(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            LevelSegmentedItem(
                                selected = level == ReminderLevel.STANDARD,
                                level = ReminderLevel.STANDARD,
                                isFirst = true,
                                isLast = false,
                                title = stringResource(R.string.level_standard_title),
                                description = stringResource(R.string.level_standard_desc),
                                onClick = { level = ReminderLevel.STANDARD },
                            )
                            LevelSegmentedItem(
                                selected = level == ReminderLevel.URGENT,
                                level = ReminderLevel.URGENT,
                                isFirst = false,
                                isLast = false,
                                title = stringResource(R.string.level_urgent_title),
                                description = stringResource(R.string.level_urgent_desc),
                                onClick = { level = ReminderLevel.URGENT },
                            )
                            LevelSegmentedItem(
                                selected = level == ReminderLevel.CRITICAL,
                                level = ReminderLevel.CRITICAL,
                                isFirst = false,
                                isLast = true,
                                title = stringResource(R.string.level_critical_title),
                                description = stringResource(R.string.level_critical_desc),
                                onClick = { level = ReminderLevel.CRITICAL },
                            )
                        }

                        AnimatedVisibility(
                            visible = level == ReminderLevel.CRITICAL && !dndBypassGranted,
                            enter = expandVertically(
                                animationSpec = ExpressiveMotion.defaultSpatial<IntSize>(),
                            ) + fadeIn(animationSpec = ExpressiveMotion.defaultEffects()),
                            exit = shrinkVertically(
                                animationSpec = ExpressiveMotion.defaultSpatial<IntSize>(),
                            ) + fadeOut(animationSpec = ExpressiveMotion.defaultEffects()),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.dnd_warning_inline),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }

                    // 4. Repeat (Contained Selector Row + M3 Expressive Vertical Menu + Segmented Weekly Days)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorSectionLabel(text = stringResource(R.string.field_repeat_label))

                        RepeatSelectorSection(
                            frequency = frequency,
                            weeklyDays = weeklyDays,
                            onSelectFrequency = { frequency = it },
                            onToggleWeekday = { dayNum ->
                                weeklyDays = if (dayNum in weeklyDays && weeklyDays.size > 1) {
                                    weeklyDays - dayNum
                                } else {
                                    weeklyDays + dayNum
                                }
                            },
                        )
                    }

                    // 5. Snooze Duration (M3 Expressive Connected Button Group)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EditorSectionLabel(text = stringResource(R.string.field_snooze_label))

                        val editorSnoozeOptions = remember(initialSnooze) {
                            (SNOOZE_PRESET_MINUTES + initialSnooze.coerceIn(1, 120))
                                .distinct()
                                .sorted()
                        }
                        SnoozeConnectedButtonGroup(
                            options = editorSnoozeOptions,
                            selectedMinutes = snoozeMinutes,
                            onSelect = { snoozeMinutes = it },
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text(stringResource(R.string.dialog_discard_title)) },
            text = { Text(stringResource(R.string.dialog_discard_body)) },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text(stringResource(R.string.action_keep_editing))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onDismiss()
                    },
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.action_discard),
                        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                    )
                }
            },
        )
    }

    if (showDatePicker) {
        val utcMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initialTime = selectedTime,
            onDismiss = { showTimePicker = false },
            onConfirm = { picked ->
                selectedTime = picked
                showTimePicker = false
            },
        )
    }
}

@Composable
private fun EditorSectionLabel(text: String) {
    Text(
        text = text,
        style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/**
 * M3 Expressive Segmented List item for Alert Intensity selection:
 * - Outer corners `CornerLarge` (16dp), inner corners `CornerExtraSmall` (4dp), `2dp` gap
 * - Selected item morphs all 4 corners to `16dp` with `fastSpatial` spring
 * - Dual visual cues (color role + trailing RadioButton) and `Role.RadioButton` semantics
 */
@Composable
private fun LevelSegmentedItem(
    selected: Boolean,
    level: ReminderLevel,
    isFirst: Boolean,
    isLast: Boolean,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val spatialSpec = remember { ExpressiveMotion.fastSpatial<androidx.compose.ui.unit.Dp>() }
    val effectsSpec = remember { ExpressiveMotion.fastEffects<Color>() }

    val topCorner by animateDpAsState(
        targetValue = if (isFirst || selected) 16.dp else 4.dp,
        animationSpec = spatialSpec,
        label = "levelTopCorner",
    )
    val bottomCorner by animateDpAsState(
        targetValue = if (isLast || selected) 16.dp else 4.dp,
        animationSpec = spatialSpec,
        label = "levelBottomCorner",
    )

    val targetContainer = when {
        !selected -> MaterialTheme.colorScheme.surfaceContainerLow
        level == ReminderLevel.STANDARD -> MaterialTheme.colorScheme.secondaryContainer
        level == ReminderLevel.URGENT -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val targetContent = when {
        !selected -> MaterialTheme.colorScheme.onSurface
        level == ReminderLevel.STANDARD -> MaterialTheme.colorScheme.onSecondaryContainer
        level == ReminderLevel.URGENT -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val targetDescriptionColor = when {
        !selected -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> targetContent
    }
    val targetAccent = when (level) {
        ReminderLevel.STANDARD -> MaterialTheme.colorScheme.secondary
        ReminderLevel.URGENT -> MaterialTheme.colorScheme.primary
        ReminderLevel.CRITICAL -> MaterialTheme.colorScheme.error
    }

    val containerColor by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = effectsSpec,
        label = "levelContainer",
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = effectsSpec,
        label = "levelContent",
    )
    val descriptionColor by animateColorAsState(
        targetValue = targetDescriptionColor,
        animationSpec = effectsSpec,
        label = "levelDesc",
    )

    val icon = when (level) {
        ReminderLevel.STANDARD -> Icons.Rounded.Notifications
        ReminderLevel.URGENT -> Icons.Rounded.Alarm
        ReminderLevel.CRITICAL -> Icons.Rounded.Warning
    }
    val itemShape = RoundedCornerShape(
        topStart = topCorner,
        topEnd = topCorner,
        bottomStart = bottomCorner,
        bottomEnd = bottomCorner,
    )

    Surface(
        shape = itemShape,
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = if (selected) {
                        ExpressiveTypography.titleMediumEmphasized(MaterialTheme.typography)
                    } else {
                        MaterialTheme.typography.titleMedium
                    },
                    color = contentColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = descriptionColor,
                )
            }
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = targetAccent,
                    unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

/**
 * Contained Repeat selector row opening an M3 Expressive Vertical Menu (`tertiaryContainer`
 * selected highlight + checkmark), seamlessly joined in a 2dp segmented container with the
 * accessible 48dp-target Weekly weekday toggles when `WEEKLY` is selected.
 */
@Composable
private fun RepeatSelectorSection(
    frequency: RecurrenceFrequency,
    weeklyDays: Set<Int>,
    onSelectFrequency: (RecurrenceFrequency) -> Unit,
    onToggleWeekday: (Int) -> Unit,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    val isWeekly = frequency == RecurrenceFrequency.WEEKLY
    val isRecurring = frequency != RecurrenceFrequency.NONE

    val spatialDpSpec = remember { ExpressiveMotion.fastSpatial<androidx.compose.ui.unit.Dp>() }
    val effectsColorSpec = remember { ExpressiveMotion.fastEffects<Color>() }

    val selectorBottomCorner by animateDpAsState(
        targetValue = if (isWeekly) 4.dp else 16.dp,
        animationSpec = spatialDpSpec,
        label = "repeatBottomCorner",
    )
    val chevronRotation by animateFloatAsState(
        targetValue = if (menuExpanded) 180f else 0f,
        animationSpec = ExpressiveMotion.fastSpatial(),
        label = "repeatChevron",
    )
    val selectorContainer by animateColorAsState(
        targetValue = if (isRecurring) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = effectsColorSpec,
        label = "repeatContainer",
    )
    val selectorContent by animateColorAsState(
        targetValue = if (isRecurring) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        animationSpec = effectsColorSpec,
        label = "repeatContent",
    )

    val options = remember {
        listOf(
            Triple(RecurrenceFrequency.NONE, R.string.recurrence_none, R.string.recurrence_none_desc),
            Triple(RecurrenceFrequency.DAILY, R.string.recurrence_daily, R.string.recurrence_daily_desc),
            Triple(RecurrenceFrequency.WEEKLY, R.string.recurrence_weekly, R.string.recurrence_weekly_desc),
            Triple(RecurrenceFrequency.MONTHLY, R.string.recurrence_monthly, R.string.recurrence_monthly_desc),
            Triple(RecurrenceFrequency.YEARLY, R.string.recurrence_yearly, R.string.recurrence_yearly_desc),
        )
    }
    val selectedOption = options.first { it.first == frequency }

    val subtitleText = if (isWeekly) {
        val sorted = weeklyDays.sorted()
        if (sorted.size == 7) {
            stringResource(R.string.recurrence_daily_desc)
        } else {
            sorted.joinToString(", ") { dow ->
                DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, Locale.getDefault())
            }
        }
    } else {
        stringResource(selectedOption.third)
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                onClick = { menuExpanded = true },
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = selectorBottomCorner,
                    bottomEnd = selectorBottomCorner,
                ),
                color = selectorContainer,
                contentColor = selectorContent,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = null,
                        tint = selectorContent,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(selectedOption.second),
                            style = if (isRecurring) {
                                ExpressiveTypography.titleMediumEmphasized(MaterialTheme.typography)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            color = selectorContent,
                        )
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isRecurring) {
                                selectorContent
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = selectorContent,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(chevronRotation),
                    )
                }
            }

            // M3 Expressive Vertical Menu (standard color mapping: surfaceContainerHigh + tertiaryContainer selected)
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.widthIn(min = 240.dp),
            ) {
                options.forEach { (freq, labelRes, _) ->
                    val isSelected = freq == frequency
                    val itemBg = if (isSelected) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        Color.Transparent
                    }
                    val itemFg = if (isSelected) {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }

                    Surface(
                        color = itemBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .fillMaxWidth(),
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(labelRes),
                                    style = if (isSelected) {
                                        ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography)
                                    } else {
                                        MaterialTheme.typography.bodyLarge
                                    },
                                    color = itemFg,
                                )
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier.size(20.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = itemFg,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            },
                            onClick = {
                                onSelectFrequency(freq)
                                menuExpanded = false
                            },
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isWeekly,
            enter = expandVertically(
                animationSpec = ExpressiveMotion.defaultSpatial<IntSize>(),
            ) + fadeIn(animationSpec = ExpressiveMotion.defaultEffects()),
            exit = shrinkVertically(
                animationSpec = ExpressiveMotion.defaultSpatial<IntSize>(),
            ) + fadeOut(animationSpec = ExpressiveMotion.defaultEffects()),
        ) {
            val dayLabels = remember {
                listOf(
                    1 to R.string.day_mon_short,
                    2 to R.string.day_tue_short,
                    3 to R.string.day_wed_short,
                    4 to R.string.day_thu_short,
                    5 to R.string.day_fri_short,
                    6 to R.string.day_sat_short,
                    7 to R.string.day_sun_short,
                )
            }
            Surface(
                shape = RoundedCornerShape(
                    topStart = 4.dp,
                    topEnd = 4.dp,
                    bottomStart = 16.dp,
                    bottomEnd = 16.dp,
                ),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    for ((dayNum, shortResId) in dayLabels) {
                        val active = dayNum in weeklyDays
                        val fullDayName = remember(dayNum, context) {
                            DayOfWeek.of(dayNum).getDisplayName(TextStyle.FULL, Locale.getDefault())
                        }
                        val visualCorner by animateDpAsState(
                            targetValue = if (active) 12.dp else 20.dp,
                            animationSpec = spatialDpSpec,
                            label = "weekdayCorner_$dayNum",
                        )
                        val visualBg by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            animationSpec = effectsColorSpec,
                            label = "weekdayBg_$dayNum",
                        )
                        val visualFg by animateColorAsState(
                            targetValue = if (active) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = effectsColorSpec,
                            label = "weekdayFg_$dayNum",
                        )

                        // Accessible 48dp touch height with shape-morphing 38dp visual toggle
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .semantics { contentDescription = fullDayName }
                                .toggleable(
                                    value = active,
                                    role = Role.Checkbox,
                                    onValueChange = { onToggleWeekday(dayNum) },
                                ),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(visualCorner),
                                color = visualBg,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = stringResource(shortResId),
                                        style = if (active) {
                                            ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography)
                                        } else {
                                            MaterialTheme.typography.labelLarge
                                        },
                                        color = visualFg,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * M3 Expressive Connected Button Group for Snooze duration (2dp inner gap, CornerFull outer ends,
 * 8dp inner corners morphing to CornerFull on selection + leading checkmark + emphasized label).
 */
@Composable
private fun SnoozeConnectedButtonGroup(
    options: List<Int>,
    selectedMinutes: Int,
    onSelect: (Int) -> Unit,
) {
    val spatialDpSpec = remember { ExpressiveMotion.fastSpatial<androidx.compose.ui.unit.Dp>() }
    val effectsColorSpec = remember { ExpressiveMotion.fastEffects<Color>() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { index, mins ->
            val selected = selectedMinutes == mins
            val isFirst = index == 0
            val isLast = index == options.lastIndex

            val startCorner by animateDpAsState(
                targetValue = if (isFirst || selected) 24.dp else 8.dp,
                animationSpec = spatialDpSpec,
                label = "snoozeStartCorner_$mins",
            )
            val endCorner by animateDpAsState(
                targetValue = if (isLast || selected) 24.dp else 8.dp,
                animationSpec = spatialDpSpec,
                label = "snoozeEndCorner_$mins",
            )
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                animationSpec = effectsColorSpec,
                label = "snoozeBg_$mins",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = effectsColorSpec,
                label = "snoozeFg_$mins",
            )

            val shape = RoundedCornerShape(
                topStart = startCorner,
                bottomStart = startCorner,
                topEnd = endCorner,
                bottomEnd = endCorner,
            )

            Surface(
                shape = shape,
                color = containerColor,
                contentColor = contentColor,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .selectable(
                        selected = selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(mins) },
                    ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        text = stringResource(R.string.snooze_minutes_chip, mins),
                        style = if (selected) {
                            ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography)
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * M3-compliant Time Picker Dialog with headline, system 12h/24h format, lower-left dial/keyboard
 * mode toggle, and automatic fallback to TimeInput on height-constrained viewports.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePickerDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }
    val constrainedHeight = configuration.screenHeightDp < 500
    var useKeyboardInput by remember(constrainedHeight) { mutableStateOf(constrainedHeight) }

    val timePickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = is24Hour,
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 280.dp),
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(
                        if (useKeyboardInput) R.string.time_picker_input_title else R.string.time_picker_dial_title,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                )

                if (useKeyboardInput) {
                    TimeInput(state = timePickerState)
                } else {
                    TimePicker(state = timePickerState)
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                        Icon(
                            imageVector = if (useKeyboardInput) Icons.Rounded.Schedule else Icons.Rounded.Keyboard,
                            contentDescription = stringResource(
                                if (useKeyboardInput) R.string.cd_switch_to_dial else R.string.cd_switch_to_keyboard,
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    TextButton(
                        onClick = {
                            onConfirm(LocalTime.of(timePickerState.hour, timePickerState.minute))
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.action_confirm),
                            style = ExpressiveTypography.labelLargeEmphasized(MaterialTheme.typography),
                        )
                    }
                }
            }
        }
    }
}
