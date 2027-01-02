package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class TaskWorkWindowTest {
    @Test fun exactBoundariesAndTimezoneChanges() {
        val start = TaskWorkWindow.parse("2027-01-01T10:00:00-05:00")!!
        assertEquals(start, TaskWorkWindow.parse("2027-01-01T15:00:00Z"))
        assertEquals(start, TaskWorkWindow.parse(TaskWorkWindow.format(start, ZoneId.of("Asia/Tokyo"))))
        assertNull(TaskWorkWindow.parse("2027-01-01T10:00:00"))
        assertNull(TaskWorkWindow.parse("2027-02-30T10:00:00Z"))
        assertNull(TaskWorkWindow.parse("+10000-01-01T00:00:00Z"))
        val schedule = TaskWorkWindow.Schedule(start, start + 1000, start + 2000)
        fun at(now: Long) = TaskWorkWindow.review(schedule, start - 10000, now, false)
        assertEquals(TaskWorkWindow.Window.EARLY, at(start - 1).window)
        assertEquals(TaskWorkWindow.Window.OPEN, at(start).window)
        assertEquals(TaskWorkWindow.Window.OPEN, at(start + 999).window)
        assertEquals(TaskWorkWindow.Window.CLOSED, at(start + 1000).window)
        assertEquals(TaskWorkWindow.Deadline.OVERDUE, at(start + 2000).deadline)
        assertFalse(TaskWorkWindow.valid(schedule.copy(latest = start)))
        assertEquals(TaskWorkWindow.Window.CLOCK_INVALID, at(start - 10001).window)
    }

    @Test fun exactReviewAndManualOverrideGatePreparationAndRetry() {
        val item = TaskInbox.create("Review changes", TaskInbox.Priority.HIGH, 100)!!
        val scheduled = TaskInbox.changeSchedule(item, TaskWorkWindow.Schedule(200, 300, 400), 110)!!
        val early = TaskWorkWindow.review(scheduled.schedule, scheduled.updatedAt, 199, false)
        assertNull(TaskInbox.prepare(scheduled, SessionKind.CODEX, 199))
        assertNull(TaskInbox.prepare(scheduled, SessionKind.CODEX, 199, timingReview = early))
        assertNull(TaskInbox.prepare(scheduled, SessionKind.CODEX, 200, timingReview = early, windowReason = "Owner requests review"))
        val prepared = TaskInbox.prepare(scheduled, SessionKind.CODEX, 199, timingReview = early, windowReason = "Owner requests review")!!
        assertEquals(prepared.attempt, prepared.lastWindowOverride!!.attempt)
        assertEquals(prepared, TaskInbox.decode(TaskInbox.encode(listOf(prepared)))!!.single())
        val uncertain = TaskInbox.receipt(prepared, prepared.attempt!!, false, 201)!!
        val queued = TaskInbox.requeue(uncertain, 202)!!
        val closed = TaskWorkWindow.review(queued.schedule, queued.updatedAt, 301, false)
        assertNull(TaskInbox.prepare(queued, SessionKind.CODEX, 301, timingReview = closed))
        assertNotNull(TaskInbox.prepare(queued, SessionKind.CODEX, 301, timingReview = closed, windowReason = "Review retry"))
    }

    @Test fun staleAndDeadlineReviewCannotBeImplicitOrStaleItself() {
        val item = TaskInbox.create("Review", TaskInbox.Priority.NORMAL, 100)!!
        val threshold = 86_400_100L
        val oldReview = TaskWorkWindow.review(item.schedule, item.updatedAt, threshold - 1, false)
        val newReview = TaskWorkWindow.review(item.schedule, item.updatedAt, threshold, false)
        assertTrue(newReview.stale)
        assertNull(TaskInbox.prepare(item, SessionKind.CODEX, threshold))
        assertNull(TaskInbox.prepare(item, SessionKind.CODEX, threshold, timingReview = oldReview))
        assertNotNull(TaskInbox.prepare(item, SessionKind.CODEX, threshold, timingReview = newReview))
        val schedule = TaskWorkWindow.Schedule(deadline = threshold * 4)
        assertEquals(TaskWorkWindow.Deadline.ON_TRACK, TaskWorkWindow.review(schedule, 100, 200, false).deadline)
        assertEquals(TaskWorkWindow.Deadline.AT_RISK, TaskWorkWindow.review(schedule, 100, 200, true).deadline)
    }
}
