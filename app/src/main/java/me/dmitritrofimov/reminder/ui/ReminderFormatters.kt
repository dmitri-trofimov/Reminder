package me.dmitritrofimov.reminder.ui

import android.content.Context
import android.text.format.DateFormat
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import me.dmitritrofimov.reminder.R
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

object ReminderFormatters {
    private val time24Formatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    private val time12Formatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
    private val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault())
    private val dateWithYearFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.getDefault())

    fun formatTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(time24Formatter)
    }

    fun formatTime(context: Context, epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val formatter = if (DateFormat.is24HourFormat(context)) time24Formatter else time12Formatter
        return Instant.ofEpochMilli(epochMillis).atZone(zoneId).format(formatter)
    }

    fun formatDate(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val target = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        val now = Instant.now().atZone(zoneId)
        return if (target.year == now.year) {
            target.format(dateFormatter)
        } else {
            target.format(dateWithYearFormatter)
        }
    }

    fun formatRecurrence(context: Context, rule: RecurrenceRule): String {
        return when (rule.frequency) {
            RecurrenceFrequency.NONE -> context.getString(R.string.recurrence_none)
            RecurrenceFrequency.DAILY -> context.getString(R.string.recurrence_daily)
            RecurrenceFrequency.WEEKLY -> {
                val sortedDays = rule.daysOfWeek.sorted()
                if (sortedDays.isEmpty() || sortedDays.size == 7) {
                    context.getString(R.string.recurrence_daily)
                } else {
                    sortedDays.joinToString(", ") { dow ->
                        DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, Locale.getDefault())
                    }
                }
            }
            RecurrenceFrequency.MONTHLY -> context.getString(R.string.recurrence_monthly)
            RecurrenceFrequency.YEARLY -> context.getString(R.string.recurrence_yearly)
        }
    }

    fun levelShortName(context: Context, level: ReminderLevel): String {
        return when (level) {
            ReminderLevel.STANDARD -> context.getString(R.string.level_standard_short)
            ReminderLevel.URGENT -> context.getString(R.string.level_urgent_short)
            ReminderLevel.CRITICAL -> context.getString(R.string.level_critical_short)
        }
    }
}
