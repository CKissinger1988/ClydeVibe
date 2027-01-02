package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangeBudgetPolicyTest {

    @Test fun limit_withinBudget() {
        val limit = ChangeBudgetPolicy.Limit(
            category = "files",
            limit = 100,
            description = "Maximum files allowed",
            currentCount = 50,
            periodInstantMs = 100000L,
            isEnabled = true
        )
        val result = ChangeBudgetPolicy.evaluate(listOf(limit), 5000L)
        assertTrue(result.withinBudget)
        assertEquals(0, result.exceededLimits.size)
        assertTrue(result.reason.contains("within limits"))
    }

    @Test fun limit_exceeded() {
        val limit = ChangeBudgetPolicy.Limit(
            category = "lines",
            limit = 500,
            description = "Maximum lines allowed",
            currentCount = 600,
            periodInstantMs = 100000L,
            isEnabled = true
        )
        val result = ChangeBudgetPolicy.evaluate(listOf(limit), 5000L)
        assertFalse(result.withinBudget)
        assertEquals(1, result.exceededLimits.size)
        assertTrue(result.exceededLimits.contains("lines: 600 > 500"))
        assertTrue(result.reason.contains("exceeded"))
    }

    @Test fun limit_disabled() {
        val limit = ChangeBudgetPolicy.Limit(
            category = "protected-paths",
            limit = 10,
            description = "Protected paths count",
            currentCount = 15,
            periodInstantMs = 100000L,
            isEnabled = false
        )
        val result = ChangeBudgetPolicy.evaluate(listOf(limit), 5000L)
        assertTrue(result.withinBudget) // disabled limits don't count
        assertEquals(0, result.exceededLimits.size)
    }

    @Test fun multiple_limits() {
        val limits = listOf(
            ChangeBudgetPolicy.Limit(
                category = "files",
                limit = 50,
                description = "Max files",
                currentCount = 30,
                periodInstantMs = 100000L,
                isEnabled = true
            ),
            ChangeBudgetPolicy.Limit(
                category = "lines",
                limit = 1000,
                description = "Max lines",
                currentCount = 1200,
                periodInstantMs = 100000L,
                isEnabled = true
            )
        )
        val result = ChangeBudgetPolicy.evaluate(limits, 5000L)
        assertFalse(result.withinBudget)
        assertEquals(1, result.exceededLimits.size)
        assertTrue(result.exceededLimits.contains("lines: 1200 > 1000"))
    }

    @Test fun periodExpired_resetsCountsAndDoesNotReportAStaleReset() {
        val limit = ChangeBudgetPolicy.Limit(
            category = "files",
            limit = 50,
            description = "Max files",
            currentCount = 80,
            periodInstantMs = 1000L, // expired immediately
            isEnabled = true
        )
        val result = ChangeBudgetPolicy.evaluate(listOf(limit), 2000L) // now past expiry
        assertTrue(result.withinBudget)
        assertTrue(result.exceededLimits.isEmpty())
        assertNull(result.nextResetAtMs)
    }

    @Test fun nextResetUsesEarliestActivePeriod() {
        val result = ChangeBudgetPolicy.evaluate(
            listOf(
                ChangeBudgetPolicy.Limit("files", 10, null, 0, 20_000L),
                ChangeBudgetPolicy.Limit("lines", 10, null, 0, 30_000L),
            ),
            5_000L,
        )
        assertEquals(20_000L, result.nextResetAtMs)
    }

    @Test fun changeBudgetResult_creation() {
        val result = ChangeBudgetPolicy.Result(
            withinBudget = true,
            exceededLimits = emptyList(),
            reason = "All budgets OK",
            nextResetAtMs = 100000L
        )
        assertTrue(result.withinBudget)
        assertEquals(0, result.exceededLimits.size)
        assertTrue(result.reason.contains("OK"))
        assertEquals(100000L, result.nextResetAtMs)
    }
}
