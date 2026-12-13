package me.dmitritrofimov.reminder.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.Reminder
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

data class ReminderDraft(
    val id: String?,
    val title: String,
    val notes: String,
    val triggerAtEpochMillis: Long,
    val level: ReminderLevel,
    val recurrence: RecurrenceRule,
    val snoozeDurationMinutes: Int,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderEditorSheet(
    initial: Reminder?,
    dndBypassGranted: Boolean,
    onDismiss: () -> Unit,
    onSave: (ReminderDraft) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val zone = remember { ZoneId.systemDefault() }
    val initialZdt = remember(initial) {
        if (initial != null) {
            Instant.ofEpochMilli(initial.triggerAtEpochMillis).atZone(zone)
        } else {
            ZonedDateTime.now(zone).plusMinutes(15).withSecond(0).withNano(0)
        }
    }

    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var selectedDate by remember { mutableStateOf(initialZdt.toLocalDate()) }
    var selectedTime by remember { mutableStateOf(initialZdt.toLocalTime().withSecond(0).withNano(0)) }
    var level by remember { mutableStateOf(initial?.level ?: ReminderLevel.ALARM) }
    var frequency by remember { mutableStateOf(initial?.recurrence?.frequency ?: RecurrenceFrequency.NONE) }
    var weeklyDays by remember {
        mutableStateOf(
            initial?.recurrence?.daysOfWeek?.takeIf { it.isNotEmpty() }
                ?: setOf(initialZdt.dayOfWeek.value),
        )
    }
    var snoozeMinutes by remember {
        mutableIntStateOf(initial?.snoozeDurationMinutes ?: Reminder.DEFAULT_SNOOZE_MINUTES)
    }
    var titleError by remember { mutableStateOf(false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val triggerMillis = remember(selectedDate, selectedTime) {
        ZonedDateTime.of(selectedDate, selectedTime, zone).toInstant().toEpochMilli()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(if (initial == null) R.string.editor_new_title else R.string.editor_edit_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (initial != null && onDelete != null) {
                    IconButton(onClick = { onDelete(initial.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_reminder),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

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
                supportingText = if (titleError) {
                    { Text(stringResource(R.string.error_title_required)) }
                } else {
                    null
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text(stringResource(R.string.field_notes_label)) },
                maxLines = 3,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Date & Time Section
            Text(
                text = stringResource(R.string.field_when_label),
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    onClick = { showDatePicker = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = stringResource(R.string.action_pick_date),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = ReminderFormatters.formatDate(triggerMillis, zone),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }

                Surface(
                    onClick = { showTimePicker = true },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(0.85f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccessTime,
                            contentDescription = stringResource(R.string.action_pick_time),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = ReminderFormatters.formatTime(triggerMillis, zone),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AssistChip(
                    onClick = {
                        val t = ZonedDateTime.now(zone).plusMinutes(5).withSecond(0).withNano(0)
                        selectedDate = t.toLocalDate()
                        selectedTime = t.toLocalTime()
                    },
                    label = { Text(stringResource(R.string.preset_in_5m)) },
                )
                AssistChip(
                    onClick = {
                        val t = ZonedDateTime.now(zone).plusMinutes(15).withSecond(0).withNano(0)
                        selectedDate = t.toLocalDate()
                        selectedTime = t.toLocalTime()
                    },
                    label = { Text(stringResource(R.string.preset_in_15m)) },
                )
                AssistChip(
                    onClick = {
                        val t = ZonedDateTime.now(zone).plusHours(1).withSecond(0).withNano(0)
                        selectedDate = t.toLocalDate()
                        selectedTime = t.toLocalTime()
                    },
                    label = { Text(stringResource(R.string.preset_in_1h)) },
                )
                AssistChip(
                    onClick = {
                        val tomorrow = LocalDate.now(zone).plusDays(1)
                        selectedDate = tomorrow
                        selectedTime = LocalTime.of(9, 0)
                    },
                    label = { Text(stringResource(R.string.preset_tomorrow_9am)) },
                )
            }

            // Alert Level Section
            Text(
                text = stringResource(R.string.field_level_label),
                style = MaterialTheme.typography.titleMedium,
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LevelChoiceCard(
                    selected = level == ReminderLevel.GENTLE,
                    level = ReminderLevel.GENTLE,
                    title = stringResource(R.string.level_gentle_title),
                    description = stringResource(R.string.level_gentle_desc),
                    onClick = { level = ReminderLevel.GENTLE },
                )
                LevelChoiceCard(
                    selected = level == ReminderLevel.ALARM,
                    level = ReminderLevel.ALARM,
                    title = stringResource(R.string.level_alarm_title),
                    description = stringResource(R.string.level_alarm_desc),
                    onClick = { level = ReminderLevel.ALARM },
                )
                LevelChoiceCard(
                    selected = level == ReminderLevel.CRITICAL,
                    level = ReminderLevel.CRITICAL,
                    title = stringResource(R.string.level_critical_title),
                    description = stringResource(R.string.level_critical_desc),
                    onClick = { level = ReminderLevel.CRITICAL },
                )
                if (level == ReminderLevel.CRITICAL && !dndBypassGranted) {
                    Text(
                        text = stringResource(R.string.dnd_warning_inline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }

            // Recurrence Section
            Text(
                text = stringResource(R.string.field_repeat_label),
                style = MaterialTheme.typography.titleMedium,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val frequencies = listOf(
                    RecurrenceFrequency.NONE to R.string.recurrence_none,
                    RecurrenceFrequency.DAILY to R.string.recurrence_daily,
                    RecurrenceFrequency.WEEKLY to R.string.recurrence_weekly,
                    RecurrenceFrequency.MONTHLY to R.string.recurrence_monthly,
                    RecurrenceFrequency.YEARLY to R.string.recurrence_yearly,
                )
                for ((freq, labelRes) in frequencies) {
                    FilterChip(
                        selected = frequency == freq,
                        onClick = { frequency = freq },
                        label = { Text(stringResource(labelRes)) },
                    )
                }
            }

            if (frequency == RecurrenceFrequency.WEEKLY) {
                val dayLabels = listOf(
                    1 to R.string.day_mon_short,
                    2 to R.string.day_tue_short,
                    3 to R.string.day_wed_short,
                    4 to R.string.day_thu_short,
                    5 to R.string.day_fri_short,
                    6 to R.string.day_sat_short,
                    7 to R.string.day_sun_short,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    for ((dayNum, resId) in dayLabels) {
                        val active = dayNum in weeklyDays
                        Surface(
                            shape = CircleShape,
                            color = if (active) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable {
                                    weeklyDays = if (active && weeklyDays.size > 1) {
                                        weeklyDays - dayNum
                                    } else {
                                        weeklyDays + dayNum
                                    }
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = stringResource(resId),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (active) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Snooze Duration Section
            Text(
                text = stringResource(R.string.field_snooze_label),
                style = MaterialTheme.typography.titleMedium,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30).forEach { mins ->
                    FilterChip(
                        selected = snoozeMinutes == mins,
                        onClick = { snoozeMinutes = mins },
                        label = { Text(stringResource(R.string.snooze_minutes_chip, mins)) },
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }

                Button(
                    onClick = {
                        if (title.isBlank()) {
                            titleError = true
                            return@Button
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
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp),
                    shape = RoundedCornerShape(26.dp),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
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
        val timePickerState = rememberTimePickerState(
            initialHour = selectedTime.hour,
            initialMinute = selectedTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedTime = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
            text = {
                TimePicker(state = timePickerState)
            },
        )
    }
}

@Composable
private fun LevelChoiceCard(
    selected: Boolean,
    level: ReminderLevel,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val containerColor = when {
        !selected -> MaterialTheme.colorScheme.surfaceContainerLow
        level == ReminderLevel.GENTLE -> MaterialTheme.colorScheme.secondaryContainer
        level == ReminderLevel.ALARM -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = when {
        !selected -> MaterialTheme.colorScheme.onSurface
        level == ReminderLevel.GENTLE -> MaterialTheme.colorScheme.onSecondaryContainer
        level == ReminderLevel.ALARM -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val borderColor = when {
        !selected -> MaterialTheme.colorScheme.outlineVariant
        level == ReminderLevel.GENTLE -> MaterialTheme.colorScheme.secondary
        level == ReminderLevel.ALARM -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.error
    }
    val icon = when (level) {
        ReminderLevel.GENTLE -> Icons.Rounded.Notifications
        ReminderLevel.ALARM -> Icons.Rounded.Alarm
        ReminderLevel.CRITICAL -> Icons.Rounded.Warning
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = contentColor,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.82f),
                )
            }
        }
    }
}
