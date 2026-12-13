package me.dmitritrofimov.reminder.shared.domain

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule

object RecurrenceCalculator {

    /**
     * Computes the next firing instant strictly after [referenceMillis] for a recurring reminder,
     * preserving local wall-clock time across DST changes and clamping month-end dates safely.
     * Returns null when [rule.frequency] is [RecurrenceFrequency.NONE].
     */
    fun nextOccurrenceAfter(
        currentTriggerMillis: Long,
        rule: RecurrenceRule,
        referenceMillis: Long,
        zoneId: ZoneId,
    ): Long? {
        val normalized = rule.normalized()
        if (!normalized.isRecurring) return null

        val base = Instant.ofEpochMilli(currentTriggerMillis).atZone(zoneId)
        val localTime = base.toLocalTime()
        val referenceInstant = Instant.ofEpochMilli(referenceMillis)

        return when (normalized.frequency) {
            RecurrenceFrequency.NONE -> null

            RecurrenceFrequency.DAILY -> {
                var candidateDate = base.toLocalDate().plusDays(1)
                var candidate = ZonedDateTime.of(candidateDate, localTime, zoneId)
                while (!candidate.toInstant().isAfter(referenceInstant)) {
                    candidateDate = candidateDate.plusDays(1)
                    candidate = ZonedDateTime.of(candidateDate, localTime, zoneId)
                }
                candidate.toInstant().toEpochMilli()
            }

            RecurrenceFrequency.WEEKLY -> {
                val allowedDays = normalized.daysOfWeek.ifEmpty { setOf(base.dayOfWeek.value) }
                var candidateDate = base.toLocalDate().plusDays(1)
                var guard = 0
                while (guard < 4000) {
                    if (candidateDate.dayOfWeek.value in allowedDays) {
                        val candidate = ZonedDateTime.of(candidateDate, localTime, zoneId)
                        if (candidate.toInstant().isAfter(referenceInstant)) {
                            return candidate.toInstant().toEpochMilli()
                        }
                    }
                    candidateDate = candidateDate.plusDays(1)
                    guard++
                }
                base.plusWeeks(1).toInstant().toEpochMilli()
            }

            RecurrenceFrequency.MONTHLY -> {
                val anchorDay = normalized.anchorDayOfMonth ?: base.dayOfMonth
                var ym = YearMonth.of(base.year, base.month).plusMonths(1)
                var candidate = zonedDateTimeClamped(ym.year, ym.monthValue, anchorDay, localTime, zoneId)
                while (!candidate.toInstant().isAfter(referenceInstant)) {
                    ym = ym.plusMonths(1)
                    candidate = zonedDateTimeClamped(ym.year, ym.monthValue, anchorDay, localTime, zoneId)
                }
                candidate.toInstant().toEpochMilli()
            }

            RecurrenceFrequency.YEARLY -> {
                val anchorDay = normalized.anchorDayOfMonth ?: base.dayOfMonth
                val month = base.monthValue
                var year = base.year + 1
                var candidate = zonedDateTimeClamped(year, month, anchorDay, localTime, zoneId)
                while (!candidate.toInstant().isAfter(referenceInstant)) {
                    year++
                    candidate = zonedDateTimeClamped(year, month, anchorDay, localTime, zoneId)
                }
                candidate.toInstant().toEpochMilli()
            }
        }
    }

    /**
     * When re-enabling a reminder whose saved trigger time is already in the past, computes the
     * next sensible future firing time (preserving wall-clock time-of-day).
     */
    fun rollForwardIfPast(
        triggerMillis: Long,
        rule: RecurrenceRule,
        nowMillis: Long,
        zoneId: ZoneId,
    ): Long {
        if (triggerMillis > nowMillis) return triggerMillis
        if (rule.isRecurring) {
            return nextOccurrenceAfter(triggerMillis, rule, nowMillis, zoneId) ?: triggerMillis
        }
        val base = Instant.ofEpochMilli(triggerMillis).atZone(zoneId)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        var candidate = ZonedDateTime.of(today, base.toLocalTime(), zoneId)
        if (!candidate.toInstant().isAfter(Instant.ofEpochMilli(nowMillis))) {
            candidate = ZonedDateTime.of(today.plusDays(1), base.toLocalTime(), zoneId)
        }
        return candidate.toInstant().toEpochMilli()
    }

    fun withAnchorDay(rule: RecurrenceRule, triggerMillis: Long, zoneId: ZoneId): RecurrenceRule {
        val normalized = rule.normalized()
        return when (normalized.frequency) {
            RecurrenceFrequency.MONTHLY, RecurrenceFrequency.YEARLY -> {
                if (normalized.anchorDayOfMonth != null) {
                    normalized
                } else {
                    val day = Instant.ofEpochMilli(triggerMillis).atZone(zoneId).dayOfMonth
                    normalized.copy(anchorDayOfMonth = day)
                }
            }
            RecurrenceFrequency.WEEKLY -> {
                if (normalized.daysOfWeek.isNotEmpty()) {
                    normalized
                } else {
                    val dow = Instant.ofEpochMilli(triggerMillis).atZone(zoneId).dayOfWeek.value
                    normalized.copy(daysOfWeek = setOf(dow))
                }
            }
            else -> normalized
        }
    }

    private fun zonedDateTimeClamped(
        year: Int,
        month: Int,
        anchorDay: Int,
        localTime: java.time.LocalTime,
        zoneId: ZoneId,
    ): ZonedDateTime {
        val ym = YearMonth.of(year, month)
        val clampedDay = anchorDay.coerceAtMost(ym.lengthOfMonth())
        return ZonedDateTime.of(LocalDate.of(year, month, clampedDay), localTime, zoneId)
    }
}
