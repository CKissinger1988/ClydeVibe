package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskProgressEvidenceTest {

    @Test fun recordSignal_createsValidSignal() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001",
            TaskProgressEvidence.SignalType.CHECKPOINT_CREATED,
            1000L,
            "Owner checkpoint saved"
        )
        assertEquals("rev-001", signal.taskRevisionId)
        assertEquals(TaskProgressEvidence.SignalType.CHECKPOINT_CREATED, signal.signalType)
        assertEquals(1000L, signal.observedAtMs)
        assertEquals("Owner checkpoint saved", signal.description)
    }

    @Test fun recordSignal_invalidInputs_rejected() {
        try {
            TaskProgressEvidence.recordSignal("", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 1000L, null)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("taskRevisionId"))
        }

        try {
            TaskProgressEvidence.recordSignal("rev-001", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 0L, null)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("observedAtMs"))
        }
    }

    @Test fun evaluate_noSignals() {
        val eval = TaskProgressEvidence.evaluate("rev-001", emptyList(), 10000L)
        assertFalse(eval.hasEvidence)
        assertNull(eval.latestSignal)
        assertNull(eval.evidenceAgeMs)
        assertTrue(eval.conclusion.contains("No recent progress evidence"))
    }

    @Test fun evaluate_withRecentSignal() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 9000L, "Output observed"
        )
        val eval = TaskProgressEvidence.evaluate("rev-001", listOf(signal), 10000L)
        assertTrue(eval.hasEvidence)
        assertNotNull(eval.latestSignal)
        assertEquals(1000L, eval.evidenceAgeMs)
        assertTrue(eval.conclusion.contains("Terminal activity"))
    }

    @Test fun evaluate_staleSignal() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001", TaskProgressEvidence.SignalType.CHECKPOINT_CREATED, 1000L, "Checkpoint saved"
        )
        // Signal is 11 minutes old, beyond MAX_AGE_MS (10 min)
        val eval = TaskProgressEvidence.evaluate("rev-001", listOf(signal), 700000L)
        assertFalse(eval.hasEvidence)
        assertNull(eval.latestSignal)
    }

    @Test fun evaluate_checkpointCreated_conclusion() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001", TaskProgressEvidence.SignalType.CHECKPOINT_CREATED, 9000L, null
        )
        val eval = TaskProgressEvidence.evaluate("rev-001", listOf(signal), 10000L)
        assertTrue(eval.conclusion.contains("Checkpoint created"))
    }

    @Test fun evaluate_providerResponse_conclusion() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001", TaskProgressEvidence.SignalType.PROVIDER_RESPONSE, 9000L, null
        )
        val eval = TaskProgressEvidence.evaluate("rev-001", listOf(signal), 10000L)
        assertTrue(eval.conclusion.contains("Provider response"))
        assertTrue(eval.conclusion.contains("not proof"))
    }

    @Test fun evaluate_recoveryFailure_isNotDescribedAsProgress() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001", TaskProgressEvidence.SignalType.RECOVERY_FAILED, 9000L, null
        )
        val eval = TaskProgressEvidence.evaluate("rev-001", listOf(signal), 10000L)
        assertTrue(eval.hasEvidence)
        assertTrue(eval.conclusion.contains("Recovery failure"))
        assertTrue(eval.conclusion.contains("not evidence of progress"))
    }

    @Test fun evaluate_wrongTask_rejected() {
        val signal = TaskProgressEvidence.recordSignal(
            "rev-001", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 9000L, null
        )
        val eval = TaskProgressEvidence.evaluate("rev-002", listOf(signal), 10000L)
        assertFalse(eval.hasEvidence)
    }

    @Test fun evaluate_invalidInputs() {
        try {
            TaskProgressEvidence.evaluate("", emptyList(), 10000L)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("taskRevisionId"))
        }

        try {
            TaskProgressEvidence.evaluate("rev-001", emptyList(), 0L)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("nowMs"))
        }
    }

    @Test fun isStale_futureTimestamp() {
        val signal = TaskProgressEvidence.recordSignal("rev-001", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 10000L, null)
        assertTrue(TaskProgressEvidence.isStale(signal, 5000L))
    }

    @Test fun isStale_oldSignal() {
        val signal = TaskProgressEvidence.recordSignal("rev-001", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 1000L, null)
        assertTrue(TaskProgressEvidence.isStale(signal, 700000L))
    }

    @Test fun isStale_freshSignal() {
        val signal = TaskProgressEvidence.recordSignal("rev-001", TaskProgressEvidence.SignalType.TERMINAL_ACTIVITY, 1000L, null)
        assertFalse(TaskProgressEvidence.isStale(signal, 2000L))
    }
}
