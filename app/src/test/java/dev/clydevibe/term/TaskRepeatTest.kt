package dev.clydevibe.term

import java.time.ZonedDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class TaskRepeatTest {
    @Test fun weeklyCalendarRepeatAcrossFallBack() {
        val zone = ZoneId.of("America/New_York")
        val start = ZonedDateTime.of(2027, 11, 1, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val next = TaskRepeat.next(start, TaskRepeat.Interval.WEEKLY, zone)!!
        assertEquals(169 * 3600000L, next - start)
        assertEquals(9, java.time.Instant.ofEpochMilli(next).atZone(zone).hour)
    }

    @Test fun invalidAndOverflowingTimesAreRejected() {
        val zone = ZoneId.of("UTC")
        assertNull(TaskRepeat.next(0, TaskRepeat.Interval.DAILY, zone))
        assertNull(TaskRepeat.next(Long.MAX_VALUE, TaskRepeat.Interval.WEEKLY, zone))
        val entry = TaskInbox.create("Review tests", TaskInbox.Priority.NORMAL, 100)!!
        val scheduled = TaskInbox.changeSchedule(entry, TaskWorkWindow.Schedule(253402300799999L), 110)!!
        val complete = TaskInbox.complete(scheduled, 150)!!
        assertNull(TaskRepeat.create(complete, scheduled.schedule.earliest!!, TaskRepeat.Interval.DAILY, zone, 200))
        val lastDay = ZonedDateTime.of(9999, 12, 31, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertNull(TaskRepeat.next(lastDay, TaskRepeat.Interval.DAILY, zone))
    }

    @Test fun repeatedAdvanceOnlyConsumesCompletedRules() {
        val zone = ZoneId.of("UTC")
        val entry = TaskInbox.create("Review tests", TaskInbox.Priority.NORMAL, 100)!!
        val scheduled = TaskInbox.changeSchedule(entry, TaskWorkWindow.Schedule(1000, 2000, 3000), 110)!!
            .copy(repeat = TaskRepeat.Interval.WEEKLY)
        assertEquals(listOf(scheduled), TaskRepeat.advance(listOf(scheduled), 200, zone))
        val completed = TaskInbox.complete(scheduled, 150)!!
        val advanced = TaskRepeat.advance(listOf(completed), 200, zone)
        val next = advanced.last()
        val week = 7 * 86400000L
        assertEquals(TaskWorkWindow.Schedule(1000 + week, 2000 + week, 3000 + week), next.schedule)
        assertNotEquals(completed.id, next.id)
        assertEquals(advanced, TaskRepeat.advance(advanced, 201, zone))
        assertEquals(advanced, TaskRepeat.advance(advanced, 202, zone))
    }

    @Test fun calendarDayPreservesLocalTimeAcrossDst() {
        val zone = ZoneId.of("America/New_York")
        val start = ZonedDateTime.of(2027, 3, 13, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val next = TaskRepeat.next(start, TaskRepeat.Interval.DAILY, zone)!!
        assertEquals(23 * 3600000L, next - start)
        assertEquals(9, java.time.Instant.ofEpochMilli(next).atZone(zone).hour)
    }
    @Test fun freshOccurrenceRequiresCompletion() {
        val entry = TaskInbox.create("Review tests", TaskInbox.Priority.NORMAL, 100)!!
        assertNull(TaskRepeat.create(entry, 100, TaskRepeat.Interval.DAILY, ZoneId.of("UTC"), 200))
        val complete = TaskInbox.complete(entry, 150)!!
        val next = TaskRepeat.create(complete, 100, TaskRepeat.Interval.DAILY, ZoneId.of("UTC"), 200)!!
        assertNotEquals(entry.id, next.id)
        assertEquals(TaskInbox.State.QUEUED, next.state)
        assertNull(next.attempt)
    }
    @Test fun completedOccurrenceAdvancesOnceAndPersistsRule() {
        val entry = TaskInbox.create("Review tests", TaskInbox.Priority.NORMAL, 100)!!
        val scheduled = TaskInbox.changeSchedule(entry, TaskWorkWindow.Schedule(1000), 110)!!
            .copy(repeat = TaskRepeat.Interval.DAILY)
        val completed = TaskInbox.complete(scheduled, 150)!!
        val zone = ZoneId.of("UTC")
        val advanced = TaskRepeat.advance(listOf(completed), 200, zone)
        assertEquals(2, advanced.size)
        assertNull(advanced.first().repeat)
        assertEquals(TaskRepeat.Interval.DAILY, advanced.last().repeat)
        assertEquals(advanced, TaskInbox.decode(TaskInbox.encode(advanced)))
        assertEquals(advanced, TaskRepeat.advance(advanced, 201, zone))
    }
    @Test fun backgroundAdvanceWaitsUntilNextOccurrence() {
        val zone = java.time.ZoneId.of("UTC")
        val start = 1_700_000_000_000L
        val entry = TaskInbox.create("Review", TaskInbox.Priority.NORMAL, start)!!
        val source = TaskInbox.changeSchedule(entry, TaskWorkWindow.Schedule(earliest = start), start)!!
            .copy(state = TaskInbox.State.COMPLETE, repeat = TaskRepeat.Interval.DAILY)
        val due = TaskRepeat.next(start, TaskRepeat.Interval.DAILY, zone)!!
        assertEquals(listOf(source), TaskRepeat.advance(listOf(source), due - 1, zone, dueOnly = true))
        val advanced = TaskRepeat.advance(listOf(source), due, zone, dueOnly = true)
        assertEquals(2, advanced.size)
        assertEquals(due, advanced.last().schedule.earliest)
        assertEquals(advanced, TaskRepeat.advance(advanced, due, zone, dueOnly = true))
    }
}
