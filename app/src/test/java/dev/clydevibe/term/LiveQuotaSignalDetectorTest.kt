package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveQuotaSignalDetectorTest {

    @Test fun classifyOutputLine_quotaSignal() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine(
            "rate limit reached for this model", 1000L
        )
        assertNotNull(signal)
        val s = signal!!
        assertEquals(ProviderFailoverPolicy.FailureClass.QUOTA, s.failureClass)
        assertNull(s.exitCode)
        assertEquals(1000L, s.observedAtMs)
        assertFalse(s.reason!!.contains("rate limit"))
    }

    @Test fun classifyOutputLine_nonQuota() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine(
            "connection timed out", 1000L
        )
        assertNotNull(signal)
        val s = signal!!
        assertEquals(ProviderFailoverPolicy.FailureClass.NETWORK, s.failureClass)
    }

    @Test fun classifyOutputLine_blankOrInvalid() {
        assertNull(LiveQuotaSignalDetector.classifyOutputLine("", 1000L))
        assertNull(LiveQuotaSignalDetector.classifyOutputLine("   ", 1000L))
        assertNull(LiveQuotaSignalDetector.classifyOutputLine("normal output line", 1000L))
        assertNull(LiveQuotaSignalDetector.classifyOutputLine("quota exceeded", 0L))
        assertNull(LiveQuotaSignalDetector.classifyOutputLine("quota exceeded", -1L))
    }

    @Test fun recordExitResult_quotaWithNonZeroExit() {
        val prior = LiveQuotaSignalDetector.classifyOutputLine(
            "usage limit exceeded", 1000L
        )!!
        val signal = LiveQuotaSignalDetector.recordExitResult(
            SessionKind.CODEX, 1, 2000L, prior
        )
        assertNotNull(signal)
        val s = signal!!
        assertEquals(ProviderFailoverPolicy.FailureClass.QUOTA, s.failureClass)
        assertEquals(1, s.exitCode)
        assertEquals(SessionKind.CODEX, s.sourceKind)
        assertEquals(1000L, s.observedAtMs)
    }

    @Test fun recordExitResult_cleanExitClearsSignal() {
        val prior = LiveQuotaSignalDetector.classifyOutputLine(
            "quota exceeded", 1000L
        )!!
        val signal = LiveQuotaSignalDetector.recordExitResult(
            SessionKind.OPENCODE, 0, 2000L, prior
        )
        assertNull(signal)
    }

    @Test fun recordExitResult_invalidTimestamp() {
        val prior = LiveQuotaSignalDetector.classifyOutputLine("quota exceeded", 1000L)!!
        assertNull(LiveQuotaSignalDetector.recordExitResult(SessionKind.CODEX, 429, 0L, prior))
        assertNull(LiveQuotaSignalDetector.recordExitResult(SessionKind.CODEX, 429, -1L, prior))
    }

    @Test fun processExitDoesNotImplyHttpOrNetworkFailure() {
        assertEquals(ProviderFailoverPolicy.FailureClass.UNKNOWN, LiveQuotaSignalDetector.classifyExitCode(429))
        assertEquals(ProviderFailoverPolicy.FailureClass.UNKNOWN, LiveQuotaSignalDetector.classifyExitCode(137))
    }

    @Test fun evaluate_quotaSignalWithinAge() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine("quota exhausted", 1000L)!!
        val eval = LiveQuotaSignalDetector.evaluate(2000L, signal, false)
        assertTrue(eval.quotaExhausted)
        assertNotNull(eval.signal)
        val s = eval.signal!!
        assertFalse(eval.autoRetryEnabled)
        assertTrue(eval.recommendation.contains("owner review"))
    }

    @Test fun evaluate_quotaSignalOwnerEnabledAutoRetry() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine("quota exhausted", 1000L)!!
        val eval = LiveQuotaSignalDetector.evaluate(2000L, signal, true)
        assertTrue(eval.quotaExhausted)
        assertTrue(eval.autoRetryEnabled)
    }

    @Test fun evaluate_noRecentSignal() {
        val eval = LiveQuotaSignalDetector.evaluate(2000L, null, false)
        assertFalse(eval.quotaExhausted)
        assertNull(eval.signal)
        assertTrue(eval.recommendation.contains("5 minutes"))
    }

    @Test fun evaluate_staleSignal() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine("quota exhausted", 1000L)!!
        // Signal is 10 minutes old, beyond MAX_AGE_MS (5 min)
        val eval = LiveQuotaSignalDetector.evaluate(700000L, signal, false)
        assertFalse(eval.quotaExhausted)
        assertNull(eval.signal)
    }

    @Test fun evaluate_invalidTimestamp() {
        val eval = LiveQuotaSignalDetector.evaluate(0L, null, false)
        assertFalse(eval.quotaExhausted)
        assertTrue(eval.recommendation.contains("Invalid timestamp"))
    }

    @Test fun isStale_futureTimestamp() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine("quota exhausted", 10000L)!!
        assertTrue(LiveQuotaSignalDetector.isStale(signal, 5000L))
    }

    @Test fun isStale_oldSignal() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine("quota exhausted", 1000L)!!
        assertTrue(LiveQuotaSignalDetector.isStale(signal, 400000L)) // > 5 min
    }

    @Test fun isStale_freshSignal() {
        val signal = LiveQuotaSignalDetector.classifyOutputLine("quota exhausted", 1000L)!!
        assertFalse(LiveQuotaSignalDetector.isStale(signal, 2000L))
    }
    @Test fun staleOrDifferentProviderQuotaDoesNotCarryForward() {
        val prior = LiveQuotaSignalDetector.fromRecent(
            RecentProviderFailureSignals.Signal(ProviderFailoverPolicy.FailureClass.QUOTA, 1000L), SessionKind.CODEX
        )!!
        assertFalse(LiveQuotaSignalDetector.evaluate(400000L,
            LiveQuotaSignalDetector.recordExitResult(SessionKind.CODEX, 1, 400000L, prior)).quotaExhausted)
        assertFalse(LiveQuotaSignalDetector.evaluate(2000L,
            LiveQuotaSignalDetector.recordExitResult(SessionKind.OPENCODE, 1, 2000L, prior)).quotaExhausted)
        assertNull(LiveQuotaSignalDetector.fromRecent(
            RecentProviderFailureSignals.Signal(ProviderFailoverPolicy.FailureClass.QUOTA, 1000L), SessionKind.SHELL))
        assertNull(prior.reason)
    }

    @Test fun sessionExitCorrelatesOnlyRecentOutputFromThatSession() {
        val recent = RecentProviderFailureSignals.Signal(
            ProviderFailoverPolicy.FailureClass.QUOTA, 10_000L
        )
        val signal = LiveQuotaSignalDetector.fromSessionResult(
            SessionKind.CODEX, 1, 12_000L, recent
        )!!
        assertEquals(ProviderFailoverPolicy.FailureClass.QUOTA, signal.failureClass)
        assertEquals(1, signal.exitCode)
        assertEquals(10_000L, signal.observedAtMs)
        assertEquals(SessionKind.CODEX, signal.sourceKind)

        val stale = LiveQuotaSignalDetector.fromSessionResult(
            SessionKind.CODEX, 1, 400_001L, recent
        )!!
        assertEquals(ProviderFailoverPolicy.FailureClass.TOOL, stale.failureClass)
        assertEquals(400_001L, stale.observedAtMs)
        assertFalse(LiveQuotaSignalDetector.evaluate(400_001L, stale).quotaExhausted)
    }

    @Test fun sessionExitOnly429RemainsUnknownAndMissingExitTimeFailsClosed() {
        val exitOnly = LiveQuotaSignalDetector.fromSessionResult(
            SessionKind.CODEX, 429, 12_000L, null
        )!!
        assertEquals(ProviderFailoverPolicy.FailureClass.UNKNOWN, exitOnly.failureClass)
        assertEquals(429, exitOnly.exitCode)
        assertFalse(LiveQuotaSignalDetector.evaluate(12_000L, exitOnly).quotaExhausted)
        assertNull(LiveQuotaSignalDetector.fromSessionResult(SessionKind.CODEX, 1, null, null))
    }
}
