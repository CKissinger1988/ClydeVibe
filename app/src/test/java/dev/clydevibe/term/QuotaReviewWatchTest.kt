package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertNotNull
import org.junit.Test

class QuotaReviewWatchTest {
    private fun makeWatch() = QuotaReviewWatch.arm("profile:p1:9000", "session-1", 10_000L, 500L)!!

    private fun signal(at: Long, failure: ProviderFailoverPolicy.FailureClass = ProviderFailoverPolicy.FailureClass.QUOTA) =
        LiveQuotaSignalDetector.Signal(failure, null, at, null, null)

    private fun evaluate(
        watch: QuotaReviewWatch.Watch = makeWatch(), nowWall: Long = 10_100L, nowElapsed: Long = 600L,
        revision: Long = 9_000L, started: Long = 8_000L, foreground: Boolean = true,
        paused: Boolean = false, claim: Boolean = true, evidence: LiveQuotaSignalDetector.Signal? = signal(10_050L),
        alternate: Boolean = true, revisionId: String? = "profile:p1:9000", session: String? = "session-1",
    ) = QuotaReviewWatch.evaluate(watch, revisionId, session, nowWall, nowElapsed, revision, started,
        foreground, paused, claim, evidence, alternate)

    @Test fun readyOfferRemainsRevalidatableUntilOwnerConsumesIt() {
        val watch = makeWatch()
        val result = evaluate(watch = watch)
        assertEquals(QuotaReviewWatch.Status.READY, result.status)
        assertSame(watch, result.watch)
        assertEquals(QuotaReviewWatch.Status.DISARMED,
            evaluate(watch = result.watch!!, claim = false).status)
    }

    @Test fun missingEvidenceOrAlternateWaitsWithoutConsumingWatch() {
        val watch = makeWatch()
        val noEvidence = evaluate(watch = watch, evidence = null)
        assertEquals(QuotaReviewWatch.Status.WAIT, noEvidence.status)
        assertSame(watch, noEvidence.watch)
        val noAlternate = evaluate(watch = watch, alternate = false)
        assertEquals(QuotaReviewWatch.Status.WAIT, noAlternate.status)
        assertSame(watch, noAlternate.watch)
    }

    @Test fun evidenceMustFollowArmRevisionAndProcessAndBeQuota() {
        assertEquals(QuotaReviewWatch.Status.WAIT, evaluate(evidence = signal(10_000L)).status)
        assertEquals(QuotaReviewWatch.Status.WAIT, evaluate(evidence = signal(9_000L)).status)
        assertEquals(QuotaReviewWatch.Status.WAIT, evaluate(evidence = signal(8_000L)).status)
        assertEquals(QuotaReviewWatch.Status.WAIT, evaluate(evidence = signal(10_050L, ProviderFailoverPolicy.FailureClass.NETWORK)).status)
    }

    @Test fun disarmsForBackgroundPauseIdentityClaimExpiryOrRollback() {
        val cases = listOf(
            evaluate(foreground = false),
            evaluate(paused = true),
            evaluate(claim = false),
            evaluate(revisionId = "profile:p1:9001"),
            evaluate(session = "session-2"),
            evaluate(nowElapsed = 500L + QuotaReviewWatch.TTL_MS),
            evaluate(nowWall = 9_999L),
            evaluate(nowElapsed = 499L),
        )
        cases.forEach { assertEquals(QuotaReviewWatch.Status.DISARMED, it.status); assertNull(it.watch) }
    }

    @Test fun armRejectsMissingIdentityOrInvalidClock() {
        assertNull(QuotaReviewWatch.arm(null, "s", 10L, 10L))
        assertNull(QuotaReviewWatch.arm("r", " ", 10L, 10L))
        assertNull(QuotaReviewWatch.arm("r", "s", 0L, 10L))
        assertNotNull(QuotaReviewWatch.arm("r", "s", 10L, 10L))
    }
}
