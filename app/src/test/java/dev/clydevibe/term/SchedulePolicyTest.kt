package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SchedulePolicyTest {

    @Test fun workWindow_oneShot_withinWindow_allowed() {
        val window = SchedulePolicy.WorkWindow(
            startInstantMs = 1000L,
            endInstantMs = 3600000L,
            dayOfWeek = 0,
            description = "Morning work session",
            repeat = null
        )
        val eval = SchedulePolicy.evaluateStart(window, 2000L)
        assertTrue(eval.allowed)
        assertTrue(eval.reason.contains("Within one-shot work window"))
    }

    @Test fun workWindow_oneShot_outsideWindow_notAllowed() {
        val window = SchedulePolicy.WorkWindow(
            startInstantMs = 1000L,
            endInstantMs = 3600000L,
            dayOfWeek = 0,
            description = "Morning work session",
            repeat = null
        )
        val eval = SchedulePolicy.evaluateStart(window, 3600000L) // exclusive end of window
        assertFalse(eval.allowed)
        assertTrue(eval.reason.contains("outside scheduled work window"))
    }

    @Test fun workWindow_repeatingDaily_withinWindow_allowed() {
        val window = SchedulePolicy.WorkWindow(
            startInstantMs = 1000L,
            endInstantMs = 2000L,
            dayOfWeek = 1, // Monday
            description = "Monday session",
            repeat = SchedulePolicy.RepeatRule.DAILY
        )
        // At the start instant, should be allowed
        val eval = SchedulePolicy.evaluateStart(window, 1000L)
        assertTrue(eval.allowed)
    }

    @Test fun workWindow_repeatingWeekly_withinWindow_allowed() {
        val window = SchedulePolicy.WorkWindow(
            startInstantMs = 1000L,
            endInstantMs = 2000L,
            dayOfWeek = 2, // Tuesday
            description = "Tuesday session",
            repeat = SchedulePolicy.RepeatRule.WEEKLY
        )
        val eval = SchedulePolicy.evaluateStart(window, 1000L)
        assertTrue(eval.allowed)
    }

    @Test fun dailyRepeat_returnsNextLocalOccurrenceInsteadOfFixedDayArithmetic() {
        val utc = TimeZone.getTimeZone("UTC")
        val oldZone = TimeZone.getDefault()
        TimeZone.setDefault(utc)
        try {
            val start = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 2, 9, 30, 0)
            }.timeInMillis
            val window = SchedulePolicy.WorkWindow(start, start + 60_000L, 0, null,
                SchedulePolicy.RepeatRule.DAILY)
            val now = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 2, 10, 0, 0)
            }.timeInMillis
            val expected = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 3, 9, 30, 0)
            }.timeInMillis
            assertEquals(expected, SchedulePolicy.evaluateStart(window, now).nextEligibleAtMs)
        } finally {
            TimeZone.setDefault(oldZone)
        }
    }

    @Test fun monthlyRepeat_clampsEndOfMonthAnchorAndFindsNextOccurrence() {
        val utc = TimeZone.getTimeZone("UTC")
        val oldZone = TimeZone.getDefault()
        TimeZone.setDefault(utc)
        try {
            val start = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 31, 9, 0, 0)
            }.timeInMillis
            val window = SchedulePolicy.WorkWindow(start, start + 60_000L, 0, null,
                SchedulePolicy.RepeatRule.MONTHLY)
            val now = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.FEBRUARY, 28, 10, 0, 0)
            }.timeInMillis
            val expected = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.MARCH, 31, 9, 0, 0)
            }.timeInMillis
            assertEquals(expected, SchedulePolicy.evaluateStart(window, now).nextEligibleAtMs)
            val februaryWindow = SchedulePolicy.evaluateStart(window, Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.FEBRUARY, 28, 9, 0, 0)
            }.timeInMillis)
            assertTrue(februaryWindow.allowed)
        } finally {
            TimeZone.setDefault(oldZone)
        }
    }

    @Test fun repeatingDailyCrossMidnight_remainsOpenAndDoesNotScheduleBeforeAnchor() {
        val utc = TimeZone.getTimeZone("UTC")
        val oldZone = TimeZone.getDefault()
        TimeZone.setDefault(utc)
        try {
            val start = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 2, 23, 30, 0)
            }.timeInMillis
            val window = SchedulePolicy.WorkWindow(start, start + 2 * 60 * 60 * 1000L, 0, null,
                SchedulePolicy.RepeatRule.DAILY)
            val nextMorning = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 3, 0, 30, 0)
            }.timeInMillis
            assertTrue(SchedulePolicy.evaluateStart(window, nextMorning).allowed)

            val beforeAnchor = Calendar.getInstance(utc).apply {
                clear()
                set(2025, Calendar.JANUARY, 2, 22, 0, 0)
            }.timeInMillis
            assertFalse(SchedulePolicy.evaluateStart(window, beforeAnchor).allowed)
            assertEquals(start, SchedulePolicy.evaluateStart(window, beforeAnchor).nextEligibleAtMs)
        } finally {
            TimeZone.setDefault(oldZone)
        }
    }

    @Test fun recurrenceAtCalendarMaximumFailsClosedWithoutEscapingDateOverflow() {
        val utc = TimeZone.getTimeZone("UTC")
        val oldZone = TimeZone.getDefault()
        TimeZone.setDefault(utc)
        try {
            val start = java.time.ZonedDateTime.of(9999, 12, 31, 9, 0, 0, 0,
                java.time.ZoneId.of("UTC")).toInstant().toEpochMilli()
            val window = SchedulePolicy.WorkWindow(start, start + 60_000L, 0, null,
                SchedulePolicy.RepeatRule.DAILY)
            val result = SchedulePolicy.evaluateStart(window, start + 120_000L)
            assertFalse(result.allowed)
            assertEquals(null, result.nextEligibleAtMs)
        } finally {
            TimeZone.setDefault(oldZone)
        }
    }

    @Test fun isDeadlinePassed_true() {
        assertTrue(SchedulePolicy.isDeadlinePassed(1000L, 1500L))
    }

    @Test fun isDeadlinePassed_false() {
        assertFalse(SchedulePolicy.isDeadlinePassed(1000L, 500L))
    }

    @Test fun deadlineResult_creation() {
        val result = SchedulePolicy.DeadlineResult(
            isPassed = true,
            timeRemainingMs = 60000L,
            message = "On track"
        )
        assertTrue(result.isPassed)
        assertEquals(60000L, result.timeRemainingMs)
        assertEquals("On track", result.message)
    }
}
