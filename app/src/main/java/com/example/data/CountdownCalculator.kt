package com.example.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

data class ResolvedCountdown(
    val event: CountdownEvent,
    val effectiveTargetMillis: Long,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long,
    val isPast: Boolean
) {
    val directionArrow: String
        get() = if (isPast) "↑" else "↓"

    val formattedHhMm: String
        get() = String.format(Locale.US, "%02d:%02d", hours, minutes)

    val formattedTargetDateTime: String
        get() = CountdownCalculator.formatDateTime(effectiveTargetMillis)

    /**
     * Compact single-event tile display: zero-padded day count (e.g. "01", "05").
     * When upcoming and under 1 full day (e.g. 0 days 13 hours), displays "01" day left if >= 1 hour
     * or "00" if passed, matching classic compact tile behavior while staying clear on past count-ups.
     */
    val compactTileDaysNumber: String
        get() {
            val displayDays = if (!isPast && days == 0L && (hours > 0L || minutes > 0L)) {
                1L
            } else {
                days
            }
            return String.format(Locale.US, "%02d", displayDays)
        }

    val compactTileUnitLabel: String
        get() {
            val displayDays = if (!isPast && days == 0L && (hours > 0L || minutes > 0L)) {
                1L
            } else {
                days
            }
            return when {
                isPast && displayDays == 1L -> "day ago"
                isPast -> "days ago"
                displayDays == 1L -> "day left"
                else -> "days left"
            }
        }
}

object CountdownCalculator {
    private const val ONE_SECOND_MS = 1_000L
    private const val ONE_MINUTE_MS = 60_000L
    private const val ONE_HOUR_MS = 3_600_000L
    private const val ONE_DAY_MS = 86_400_000L

    fun resolve(event: CountdownEvent, nowMillis: Long): ResolvedCountdown {
        val effectiveTarget = computeEffectiveTargetMillis(
            anchorMillis = event.targetEpochMillis,
            recurrence = event.recurrenceType,
            nowMillis = nowMillis
        )
        val delta = effectiveTarget - nowMillis
        val isPast = delta < 0L
        val absDelta = abs(delta)

        val days = absDelta / ONE_DAY_MS
        val hours = (absDelta % ONE_DAY_MS) / ONE_HOUR_MS
        val minutes = (absDelta % ONE_HOUR_MS) / ONE_MINUTE_MS
        val seconds = (absDelta % ONE_MINUTE_MS) / ONE_SECOND_MS

        return ResolvedCountdown(
            event = event,
            effectiveTargetMillis = effectiveTarget,
            days = days,
            hours = hours,
            minutes = minutes,
            seconds = seconds,
            isPast = isPast
        )
    }

    fun computeEffectiveTargetMillis(
        anchorMillis: Long,
        recurrence: RecurrenceType,
        nowMillis: Long
    ): Long {
        if (recurrence == RecurrenceType.NONE || anchorMillis >= nowMillis) {
            return anchorMillis
        }

        return when (recurrence) {
            RecurrenceType.NONE -> anchorMillis
            RecurrenceType.DAILY -> advanceFixedInterval(anchorMillis, nowMillis, ONE_DAY_MS)
            RecurrenceType.WEEKLY -> advanceFixedInterval(anchorMillis, nowMillis, 7L * ONE_DAY_MS)
            RecurrenceType.BIWEEKLY -> advanceFixedInterval(anchorMillis, nowMillis, 14L * ONE_DAY_MS)
            RecurrenceType.MONTHLY -> advanceCalendarMonths(anchorMillis, nowMillis, stepMonths = 1)
            RecurrenceType.YEARLY -> advanceCalendarMonths(anchorMillis, nowMillis, stepMonths = 12)
        }
    }

    fun nextOccurrences(
        event: CountdownEvent,
        nowMillis: Long,
        count: Int = 3
    ): List<Long> {
        val first = computeEffectiveTargetMillis(event.targetEpochMillis, event.recurrenceType, nowMillis)
        if (event.recurrenceType == RecurrenceType.NONE) {
            return listOf(first)
        }
        val results = mutableListOf(first)
        var current = first
        val anchorCal = Calendar.getInstance().apply { timeInMillis = event.targetEpochMillis }
        val anchorDay = anchorCal.get(Calendar.DAY_OF_MONTH)

        repeat(count - 1) {
            current = when (event.recurrenceType) {
                RecurrenceType.NONE -> current
                RecurrenceType.DAILY -> current + ONE_DAY_MS
                RecurrenceType.WEEKLY -> current + 7L * ONE_DAY_MS
                RecurrenceType.BIWEEKLY -> current + 14L * ONE_DAY_MS
                RecurrenceType.MONTHLY -> addMonthsPreservingAnchorDay(current, 1, anchorDay)
                RecurrenceType.YEARLY -> addMonthsPreservingAnchorDay(current, 12, anchorDay)
            }
            results.add(current)
        }
        return results
    }

    /**
     * Returns all day-of-month integers (1..31) in [year]/[month0] where [event] occurs.
     * Supports projecting recurring schedules onto any browsed calendar month.
     */
    fun occurrenceDaysInMonth(
        event: CountdownEvent,
        year: Int,
        month0: Int
    ): Set<Int> {
        val monthStart = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month0)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val monthEnd = (monthStart.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }
        val startMs = monthStart.timeInMillis
        val endMs = monthEnd.timeInMillis

        val result = mutableSetOf<Int>()
        val recurrence = event.recurrenceType

        if (recurrence == RecurrenceType.NONE) {
            if (event.targetEpochMillis in startMs until endMs) {
                val cal = Calendar.getInstance().apply { timeInMillis = event.targetEpochMillis }
                result.add(cal.get(Calendar.DAY_OF_MONTH))
            }
            return result
        }

        // For recurring events, start from anchor if after monthStart, or roll forward to >= startMs
        var cursor = if (event.targetEpochMillis >= startMs) {
            event.targetEpochMillis
        } else {
            computeEffectiveTargetMillis(event.targetEpochMillis, recurrence, startMs)
        }

        val anchorCal = Calendar.getInstance().apply { timeInMillis = event.targetEpochMillis }
        val anchorDay = anchorCal.get(Calendar.DAY_OF_MONTH)

        var safety = 0
        while (cursor < endMs && safety < 40) {
            if (cursor >= startMs) {
                val c = Calendar.getInstance().apply { timeInMillis = cursor }
                result.add(c.get(Calendar.DAY_OF_MONTH))
            }
            cursor = when (recurrence) {
                RecurrenceType.NONE -> break
                RecurrenceType.DAILY -> cursor + ONE_DAY_MS
                RecurrenceType.WEEKLY -> cursor + 7L * ONE_DAY_MS
                RecurrenceType.BIWEEKLY -> cursor + 14L * ONE_DAY_MS
                RecurrenceType.MONTHLY -> addMonthsPreservingAnchorDay(cursor, 1, anchorDay)
                RecurrenceType.YEARLY -> addMonthsPreservingAnchorDay(cursor, 12, anchorDay)
            }
            safety++
        }
        return result
    }

    fun formatDateTime(epochMillis: Long): String {
        val formatter = SimpleDateFormat("d MMMM yyyy 'at' HH:mm", Locale.getDefault())
        return formatter.format(Date(epochMillis))
    }

    fun formatDateOnly(epochMillis: Long): String {
        val formatter = SimpleDateFormat("d MMMM yyyy", Locale.getDefault())
        return formatter.format(Date(epochMillis))
    }

    fun formatTimeOnly(epochMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(epochMillis))
    }

    fun formatMonthYear(year: Int, month0: Int): String {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month0)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
    }

    private fun advanceFixedInterval(anchorMillis: Long, nowMillis: Long, intervalMs: Long): Long {
        val elapsed = nowMillis - anchorMillis
        val steps = (elapsed / intervalMs) + 1L
        return anchorMillis + steps * intervalMs
    }

    private fun advanceCalendarMonths(anchorMillis: Long, nowMillis: Long, stepMonths: Int): Long {
        val anchorCal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        val anchorYear = anchorCal.get(Calendar.YEAR)
        val anchorMonth = anchorCal.get(Calendar.MONTH)
        val anchorDay = anchorCal.get(Calendar.DAY_OF_MONTH)
        val anchorHour = anchorCal.get(Calendar.HOUR_OF_DAY)
        val anchorMinute = anchorCal.get(Calendar.MINUTE)
        val anchorSecond = anchorCal.get(Calendar.SECOND)

        val totalMonthsDiff =
            (nowCal.get(Calendar.YEAR) - anchorYear) * 12 + (nowCal.get(Calendar.MONTH) - anchorMonth)
        var steps = maxOf(0, totalMonthsDiff / stepMonths)

        fun candidateForSteps(k: Int): Long {
            val targetTotalMonths = anchorYear * 12 + anchorMonth + k * stepMonths
            val targetYear = targetTotalMonths / 12
            val targetMonth = targetTotalMonths % 12
            val cal = Calendar.getInstance().apply {
                set(Calendar.YEAR, targetYear)
                set(Calendar.MONTH, targetMonth)
                set(Calendar.DAY_OF_MONTH, 1)
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, minOf(anchorDay, maxDay))
                set(Calendar.HOUR_OF_DAY, anchorHour)
                set(Calendar.MINUTE, anchorMinute)
                set(Calendar.SECOND, anchorSecond)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        var candidate = candidateForSteps(steps)
        while (candidate < nowMillis) {
            steps++
            candidate = candidateForSteps(steps)
        }
        return candidate
    }

    private fun addMonthsPreservingAnchorDay(
        currentMillis: Long,
        deltaMonths: Int,
        anchorDay: Int
    ): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = currentMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.add(Calendar.MONTH, deltaMonths)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, minOf(anchorDay, maxDay))
        cal.set(Calendar.HOUR_OF_DAY, hour)
        cal.set(Calendar.MINUTE, minute)
        cal.set(Calendar.SECOND, second)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
