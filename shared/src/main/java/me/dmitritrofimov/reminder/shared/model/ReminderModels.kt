package me.dmitritrofimov.reminder.shared.model

import kotlinx.serialization.Serializable

@Serializable
enum class ReminderLevel(val tier: Int) {
    GENTLE(1),
    ALARM(2),
    CRITICAL(3),
    ;

    companion object {
        fun parseFlexible(raw: String?): ReminderLevel? {
            if (raw.isNullOrBlank()) return null
            return when (raw.trim().uppercase()) {
                "1", "GENTLE", "NOTIFICATION", "LOW", "SOFT" -> GENTLE
                "2", "ALARM", "RING", "MEDIUM", "NORMAL" -> ALARM
                "3", "CRITICAL", "SIREN", "URGENT", "HIGH", "HARD" -> CRITICAL
                else -> null
            }
        }
    }
}

@Serializable
enum class RecurrenceFrequency {
    NONE,
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY,
    ;

    companion object {
        fun parseFlexible(raw: String?): RecurrenceFrequency? {
            if (raw.isNullOrBlank()) return null
            return when (raw.trim().uppercase()) {
                "NONE", "ONCE", "ONE_TIME", "SINGLE" -> NONE
                "DAILY", "DAY", "EVERY_DAY" -> DAILY
                "WEEKLY", "WEEK", "EVERY_WEEK" -> WEEKLY
                "MONTHLY", "MONTH", "EVERY_MONTH" -> MONTHLY
                "YEARLY", "ANNUAL", "YEAR", "EVERY_YEAR" -> YEARLY
                else -> null
            }
        }
    }
}

@Serializable
data class RecurrenceRule(
    val frequency: RecurrenceFrequency = RecurrenceFrequency.NONE,
    /** ISO-8601 day numbers: 1 = Monday .. 7 = Sunday. Used when [frequency] == [RecurrenceFrequency.WEEKLY]. */
    val daysOfWeek: Set<Int> = emptySet(),
    /** Optional anchor day of month (1..31) so Jan 31 -> Feb 28 -> Mar 31 never drifts. */
    val anchorDayOfMonth: Int? = null,
) {
    val isRecurring: Boolean
        get() = frequency != RecurrenceFrequency.NONE

    fun normalized(): RecurrenceRule {
        val validDays = daysOfWeek.filter { it in 1..7 }.toSet()
        val validAnchor = anchorDayOfMonth?.coerceIn(1, 31)
        return when (frequency) {
            RecurrenceFrequency.NONE -> RecurrenceRule(RecurrenceFrequency.NONE)
            RecurrenceFrequency.DAILY -> RecurrenceRule(RecurrenceFrequency.DAILY)
            RecurrenceFrequency.WEEKLY -> RecurrenceRule(RecurrenceFrequency.WEEKLY, daysOfWeek = validDays)
            RecurrenceFrequency.MONTHLY -> RecurrenceRule(RecurrenceFrequency.MONTHLY, anchorDayOfMonth = validAnchor)
            RecurrenceFrequency.YEARLY -> RecurrenceRule(RecurrenceFrequency.YEARLY, anchorDayOfMonth = validAnchor)
        }
    }
}

@Serializable
data class Reminder(
    val id: String,
    val title: String,
    val notes: String = "",
    val triggerAtEpochMillis: Long,
    val level: ReminderLevel = ReminderLevel.ALARM,
    val recurrence: RecurrenceRule = RecurrenceRule(),
    val enabled: Boolean = true,
    val snoozedUntilEpochMillis: Long? = null,
    val snoozeDurationMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val lastFiredAtEpochMillis: Long? = null,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val deleted: Boolean = false,
) {
    val effectiveTriggerAtEpochMillis: Long?
        get() = if (deleted || !enabled) null else (snoozedUntilEpochMillis ?: triggerAtEpochMillis)

    val isPendingToFire: Boolean
        get() {
            val effective = effectiveTriggerAtEpochMillis ?: return false
            return lastFiredAtEpochMillis != effective
        }

    fun instanceId(fireAtEpochMillis: Long = effectiveTriggerAtEpochMillis ?: triggerAtEpochMillis): String {
        return "$id:$fireAtEpochMillis"
    }

    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 10
        const val MIN_SNOOZE_MINUTES = 1
        const val MAX_SNOOZE_MINUTES = 120
    }
}
