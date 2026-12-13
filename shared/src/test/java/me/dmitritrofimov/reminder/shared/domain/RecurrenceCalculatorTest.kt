package me.dmitritrofimov.reminder.shared.domain

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import me.dmitritrofimov.reminder.shared.model.RecurrenceFrequency
import me.dmitritrofimov.reminder.shared.model.RecurrenceRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecurrenceCalculatorTest {

    private val tallinn = ZoneId.of("Europe/Tallinn")

    @Test
    fun oneShotReturnsNull() {
        val t = zdt(2026, 3, 15, 9, 0)
        assertNull(
            RecurrenceCalculator.nextOccurrenceAfter(
                currentTriggerMillis = t,
                rule = RecurrenceRule(RecurrenceFrequency.NONE),
                referenceMillis = t,
                zoneId = tallinn,
            ),
        )
    }

    @Test
    fun dailyPreservesWallClockTimeAcrossDstSpringForward() {
        // Europe/Tallinn springs forward on 2026-03-29 at 03:00 -> 04:00
        val beforeDst = zdt(2026, 3, 28, 9, 0)
        val next = RecurrenceCalculator.nextOccurrenceAfter(
            currentTriggerMillis = beforeDst,
            rule = RecurrenceRule(RecurrenceFrequency.DAILY),
            referenceMillis = beforeDst,
            zoneId = tallinn,
        )
        val expected = zdt(2026, 3, 29, 9, 0)
        assertEquals(expected, next)
    }

    @Test
    fun weeklySelectsNextAllowedWeekday() {
        // 2026-03-16 is Monday
        val monday = zdt(2026, 3, 16, 10, 30)
        val rule = RecurrenceRule(
            frequency = RecurrenceFrequency.WEEKLY,
            daysOfWeek = setOf(1, 3, 5), // Mon, Wed, Fri
        )
        val wed = RecurrenceCalculator.nextOccurrenceAfter(monday, rule, monday, tallinn)
        assertEquals(zdt(2026, 3, 18, 10, 30), wed)

        val fri = RecurrenceCalculator.nextOccurrenceAfter(wed!!, rule, wed, tallinn)
        assertEquals(zdt(2026, 3, 20, 10, 30), fri)

        val nextMon = RecurrenceCalculator.nextOccurrenceAfter(fri!!, rule, fri, tallinn)
        assertEquals(zdt(2026, 3, 23, 10, 30), nextMon)
    }

    @Test
    fun monthlyPreservesAnchorDayWithoutDriftingAfterShortMonth() {
        val jan31 = zdt(2026, 1, 31, 10, 0)
        val rule = RecurrenceRule(RecurrenceFrequency.MONTHLY, anchorDayOfMonth = 31)

        val feb = RecurrenceCalculator.nextOccurrenceAfter(jan31, rule, jan31, tallinn)
        assertEquals(zdt(2026, 2, 28, 10, 0), feb)

        val mar = RecurrenceCalculator.nextOccurrenceAfter(feb!!, rule, feb, tallinn)
        assertEquals(zdt(2026, 3, 31, 10, 0), mar)
    }

    @Test
    fun yearlyHandlesLeapDayCleanly() {
        val leapDay = zdt(2024, 2, 29, 8, 0)
        val rule = RecurrenceRule(RecurrenceFrequency.YEARLY, anchorDayOfMonth = 29)

        val y2025 = RecurrenceCalculator.nextOccurrenceAfter(leapDay, rule, leapDay, tallinn)
        assertEquals(zdt(2025, 2, 28, 8, 0), y2025)

        val y2028 = RecurrenceCalculator.nextOccurrenceAfter(
            currentTriggerMillis = leapDay,
            rule = rule,
            referenceMillis = zdt(2027, 12, 1, 0, 0),
            zoneId = tallinn,
        )
        assertEquals(zdt(2028, 2, 29, 8, 0), y2028)
    }

    @Test
    fun rollForwardIfPastMovesOneShotToNextMatchingTime() {
        val oldTrigger = zdt(2026, 3, 10, 9, 0)
        val now = zdt(2026, 3, 15, 11, 0)
        val rolled = RecurrenceCalculator.rollForwardIfPast(
            triggerMillis = oldTrigger,
            rule = RecurrenceRule(RecurrenceFrequency.NONE),
            nowMillis = now,
            zoneId = tallinn,
        )
        assertEquals(zdt(2026, 3, 16, 9, 0), rolled)
    }

    private fun zdt(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return ZonedDateTime.of(LocalDateTime.of(year, month, day, hour, minute), tallinn)
            .toInstant()
            .toEpochMilli()
    }
}
