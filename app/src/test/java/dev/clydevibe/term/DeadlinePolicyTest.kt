package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeadlinePolicyTest {

    @Test fun deadline_evaluation_onTrack() {
        val deadline = DeadlinePolicy.Deadline(
            taskRevisionId = "rev-001",
            deadlineInstantMs = 500000L,
            priority = null,
            description = "Complete feature X",
            blockedAtMs = null
        )
        val eval = DeadlinePolicy.evaluate(deadline, 15000L)
        assertFalse(eval.isPassed)
        assertEquals(485000L, eval.timeRemainingMs)
        assertEquals(DeadlinePolicy.Status.ON_TRACK, eval.status)
        assertTrue(eval.reason.contains("on track"))
    }

    @Test fun deadline_evaluation_passed() {
        val deadline = DeadlinePolicy.Deadline(
            taskRevisionId = "rev-001",
            deadlineInstantMs = 1000L,
            priority = null,
            description = "Complete feature X",
            blockedAtMs = null
        )
        val eval = DeadlinePolicy.evaluate(deadline, 2000L)
        assertTrue(eval.isPassed)
        assertNull(eval.timeRemainingMs)
        assertEquals(DeadlinePolicy.Status.PASSED, eval.status)
        assertTrue(eval.reason.contains("passed"))
    }

    @Test fun deadline_evaluation_atRisk() {
        val deadline = DeadlinePolicy.Deadline(
            taskRevisionId = "rev-001",
            deadlineInstantMs = 20000L,
            priority = null,
            description = "Complete feature X",
            blockedAtMs = null
        )
        val eval = DeadlinePolicy.evaluate(deadline, 18000L) // 2 min remaining, < 5 min threshold
        assertFalse(eval.isPassed)
        assertEquals(2000L, eval.timeRemainingMs)
        assertEquals(DeadlinePolicy.Status.AT_RISK, eval.status)
        assertTrue(eval.reason.contains("approaching"))
    }

    @Test fun deadline_evaluation_blocked() {
        val deadline = DeadlinePolicy.Deadline(
            taskRevisionId = "rev-001",
            deadlineInstantMs = 2000000L,
            priority = null,
            description = "Complete feature X",
            blockedAtMs = 1L
        )
        val eval = DeadlinePolicy.evaluate(deadline, 600_002L) // blocked more than 10 minutes ago
        assertFalse(eval.isPassed)
        assertEquals(DeadlinePolicy.Status.BLOCKED, eval.status)
        assertTrue(eval.reason.contains("blocked"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun deadline_evaluation_rejectsInvalidClock() {
        val deadline = DeadlinePolicy.Deadline("rev-001", 20_000L, null, null, null)
        DeadlinePolicy.evaluate(deadline, 0L)
    }
}
