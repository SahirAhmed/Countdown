package com.example

import com.example.data.CountdownCalculator
import com.example.data.CountdownEvent
import com.example.data.RecurrenceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class CountdownCalculatorTest {

    private fun epoch(year: Int, month0: Int, day: Int, hour: Int = 9, minute: Int = 0): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month0)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun monthlyRecurrenceClampsEndOfMonthCleanly() {
        // Anchor: Jan 31, 2026 at 09:00
        val anchor = epoch(2026, Calendar.JANUARY, 31, 9, 0)
        // Now: Feb 1, 2026 at 10:00 -> next should be Feb 28, 2026 at 09:00
        val now = epoch(2026, Calendar.FEBRUARY, 1, 10, 0)
        val event = CountdownEvent(
            id = "payday",
            title = "Payday",
            targetEpochMillis = anchor,
            recurrence = RecurrenceType.MONTHLY.key
        )

        val resolved = CountdownCalculator.resolve(event, now)
        assertFalse(resolved.isPast)
        assertEquals(epoch(2026, Calendar.FEBRUARY, 28, 9, 0), resolved.effectiveTargetMillis)

        // Next 3 occurrences should recover day 31 in March and clamp to 30 in April!
        val next3 = CountdownCalculator.nextOccurrences(event, now, count = 3)
        assertEquals(epoch(2026, Calendar.FEBRUARY, 28, 9, 0), next3[0])
        assertEquals(epoch(2026, Calendar.MARCH, 31, 9, 0), next3[1])
        assertEquals(epoch(2026, Calendar.APRIL, 30, 9, 0), next3[2])
    }

    @Test
    fun yearlyRecurrenceRollsForwardAfterPassing() {
        val anchor = epoch(2025, Calendar.DECEMBER, 1, 9, 0)
        val now = epoch(2026, Calendar.NOVEMBER, 29, 19, 22)
        val event = CountdownEvent(
            id = "tax",
            title = "Road Tax",
            targetEpochMillis = anchor,
            recurrence = RecurrenceType.YEARLY.key
        )

        val resolved = CountdownCalculator.resolve(event, now)
        assertFalse(resolved.isPast)
        assertEquals(epoch(2026, Calendar.DECEMBER, 1, 9, 0), resolved.effectiveTargetMillis)
        assertEquals(1L, resolved.days)
        assertEquals(13L, resolved.hours)
        assertEquals(38L, resolved.minutes)
        assertEquals("13:38", resolved.formattedHhMm)
        assertEquals("↓", resolved.directionArrow)
    }

    @Test
    fun nonRecurringPastEventCountsUp() {
        val anchor = epoch(2026, Calendar.NOVEMBER, 26, 9, 0)
        val now = epoch(2026, Calendar.NOVEMBER, 29, 19, 22)
        val event = CountdownEvent(
            id = "last_day",
            title = "Last Day",
            targetEpochMillis = anchor,
            recurrence = RecurrenceType.NONE.key
        )

        val resolved = CountdownCalculator.resolve(event, now)
        assertTrue(resolved.isPast)
        assertEquals(3L, resolved.days)
        assertEquals(10L, resolved.hours)
        assertEquals(22L, resolved.minutes)
        assertEquals("↑", resolved.directionArrow)
    }

    @Test
    fun compactTileShowsZeroPaddedDays() {
        val now = epoch(2026, Calendar.NOVEMBER, 29, 19, 22)
        val event0Days13Hours = CountdownEvent(
            id = "ftc",
            title = "Payday FTC",
            targetEpochMillis = epoch(2026, Calendar.NOVEMBER, 30, 9, 0),
            recurrence = RecurrenceType.MONTHLY.key
        )
        val resolved = CountdownCalculator.resolve(event0Days13Hours, now)
        assertEquals("01", resolved.compactTileDaysNumber)
        assertEquals("day left", resolved.compactTileUnitLabel)
    }

    @Test
    fun calendarMonthExpansionProjectsWeeklyEvents() {
        val anchor = epoch(2026, Calendar.NOVEMBER, 2, 9, 0) // Monday Nov 2
        val event = CountdownEvent(
            id = "weekly",
            title = "Weekly Sync",
            targetEpochMillis = anchor,
            recurrence = RecurrenceType.WEEKLY.key
        )
        val days = CountdownCalculator.occurrenceDaysInMonth(event, 2026, Calendar.NOVEMBER)
        assertEquals(setOf(2, 9, 16, 23, 30), days)
    }
}
