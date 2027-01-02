package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceStatePreflightTest {

    @Test fun evaluate_readyForResume_allGuardsPass() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        val result = WorkspaceStatePreflight.evaluate(
            identity,
            null,
            2,
            5000L, // checkpoint 5 seconds old
            11000L
        )
        assertTrue(result.readyForResume)
        assertFalse(result.requiresOwnerReview)
        assertFalse(result.workspaceChanged)
        assertFalse(result.checkpointStale)
        assertTrue(result.reason.contains("preflight passed"))
    }

    @Test fun evaluate_workspaceChanged_blocked() {
        val previous = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        val current = WorkspaceStatePreflight.captureIdentity("def456", 5, 2, 3, 11000L) // HEAD changed
        val result = WorkspaceStatePreflight.evaluate(
            current,
            previous,
            2,
            5000L,
            11000L
        )
        assertFalse(result.readyForResume)
        assertTrue(result.requiresOwnerReview)
        assertTrue(result.workspaceChanged)
        assertTrue(result.reason.contains("Workspace changed"))
    }

    @Test fun evaluate_checkpointStale_blocked() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        // Checkpoint is 6 minutes old (360000 ms > MAX_AGE_MS 300000)
        val result = WorkspaceStatePreflight.evaluate(
            identity,
            null,
            2,
            360000L,
            10000L
        )
        assertFalse(result.readyForResume)
        assertTrue(result.requiresOwnerReview)
        assertTrue(result.checkpointStale)
        assertTrue(result.reason.contains("stale"))
    }

    @Test fun evaluate_noActiveSessions_blocked() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        val result = WorkspaceStatePreflight.evaluate(
            identity,
            null,
            0, // no active sessions
            5000L,
            11000L
        )
        assertFalse(result.readyForResume)
        assertTrue(result.requiresOwnerReview)
        assertTrue(result.reason.contains("No active terminal sessions"))
    }

    @Test fun evaluate_invalidInputs() {
        // identity with invalid capturedAtMs
        try {
            WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 0L)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("capturedAtMs"))
        }

        // nowMs = 0 → rejected by require(nowMs > 0L)
        val identity2 = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        try {
            WorkspaceStatePreflight.evaluate(identity2, null, 2, 5000L, 0L)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("nowMs"))
        }
    }

    @Test fun evaluate_checkpointAgeNegative_meansNoCheckpoint() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        val result = WorkspaceStatePreflight.evaluate(
            identity,
            null,
            2,
            -1L, // no checkpoint retained
            11000L
        )
        // No checkpoint (-1) should not be treated as stale
        assertFalse(result.checkpointStale)
        assertTrue(result.readyForResume)
    }

    @Test fun captureIdentity_invalidCounts_rejected() {
        try {
            WorkspaceStatePreflight.captureIdentity("abc123", -1, 1, 2, 10000L)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("changedPathCount"))
        }
    }

    @Test fun isStale_futureTimestamp() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        assertTrue(WorkspaceStatePreflight.isStale(identity, 5000L))
    }

    @Test fun isStale_oldIdentity() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        assertTrue(WorkspaceStatePreflight.isStale(identity, 400000L)) // > 5 min
    }

    @Test fun isStale_freshIdentity() {
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 3, 1, 2, 10000L)
        assertFalse(WorkspaceStatePreflight.isStale(identity, 11000L))
    }
    @Test fun checkpointAgeIsDurationAndStaleOrUnknownWorkspaceRequiresReview() {
        val now = 1_800_000_000_000L
        val identity = WorkspaceStatePreflight.captureIdentity("abc123", 0, 0, 0, now)
        assertTrue(WorkspaceStatePreflight.evaluate(identity, null, 1, 5_000L, now).readyForResume)
        assertFalse(WorkspaceStatePreflight.evaluate(identity, null, 1, 300_001L, now).readyForResume)
        assertFalse(WorkspaceStatePreflight.evaluate(identity.copy(capturedAtMs = now + 1), null, 1, 0L, now).readyForResume)
        assertFalse(WorkspaceStatePreflight.evaluate(identity.copy(headCommit = null), null, 1, 0L, now).readyForResume)
    }
}
