package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OptInRetryPolicyTest {

    @Test fun evaluate_retryDisabled_defaultNotAllowed() {
        val config = OptInRetryPolicy.RetryConfig()
        assertFalse(config.enabled)
        val decision = OptInRetryPolicy.evaluate(
            config,
            ProviderFailoverPolicy.FailureClass.QUOTA,
            1,
            0L,
            10000L
        )
        assertFalse(decision.retryAllowed)
        assertEquals(1, decision.attemptNumber)
        assertNull(decision.nextRetryAtMs)
        assertTrue(decision.reason.contains("disabled"))
    }

    @Test fun evaluate_quotaFailure_retryAllowed() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true)
        val decision = OptInRetryPolicy.evaluate(
            config,
            ProviderFailoverPolicy.FailureClass.QUOTA,
            1,
            0L,
            10000L
        )
        assertTrue(decision.retryAllowed)
        assertEquals(2, decision.attemptNumber)
        assertNotNull(decision.nextRetryAtMs)
        assertTrue(decision.nextRetryAtMs!! >= 10000L + config.minCooldownMs)
    }

    @Test fun evaluate_nonQuotaFailure_notAllowed() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true)
        val decision = OptInRetryPolicy.evaluate(
            config,
            ProviderFailoverPolicy.FailureClass.NETWORK,
            1,
            0L,
            10000L
        )
        assertFalse(decision.retryAllowed)
        assertTrue(decision.reason.contains("quota-exhaustion"))
    }

    @Test fun evaluate_maxAttemptsReached_notAllowed() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true, maxAttempts = 2)
        val decision = OptInRetryPolicy.evaluate(
            config,
            ProviderFailoverPolicy.FailureClass.QUOTA,
            2,
            0L,
            10000L
        )
        assertFalse(decision.retryAllowed)
        assertTrue(decision.reason.contains("Max retry attempts"))
    }

    @Test fun evaluate_cooldownActive_notAllowed() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true, minCooldownMs = 60_000L)
        val lastAttempt = 5000L // 5 seconds ago
        val now = 10000L // only 5 seconds elapsed, less than 60 second cooldown
        val decision = OptInRetryPolicy.evaluate(
            config,
            ProviderFailoverPolicy.FailureClass.QUOTA,
            1,
            lastAttempt,
            now
        )
        assertFalse(decision.retryAllowed)
        assertNotNull(decision.nextRetryAtMs)
        assertEquals(65000L, decision.nextRetryAtMs) // 5000 + 60000
        assertTrue(decision.reason.contains("Cooldown"))
    }

    @Test fun evaluate_cooldownElapsed_retryAllowed() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true, minCooldownMs = 1000L)
        val lastAttempt = 5000L
        val now = 10000L // 5 seconds elapsed, more than 1 second cooldown
        val decision = OptInRetryPolicy.evaluate(
            config,
            ProviderFailoverPolicy.FailureClass.QUOTA,
            1,
            lastAttempt,
            now
        )
        assertTrue(decision.retryAllowed)
    }

    @Test fun evaluate_invalidInputs() {
        // currentAttempt = 0 → rejected by require(currentAttempt >= 1)
        try {
            OptInRetryPolicy.evaluate(
                OptInRetryPolicy.RetryConfig(enabled = true),
                ProviderFailoverPolicy.FailureClass.QUOTA,
                0,
                0L,
                10000L
            )
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("currentAttempt"))
        }

        // nowMs = 0 → rejected by require(nowMs > 0L)
        try {
            OptInRetryPolicy.evaluate(
                OptInRetryPolicy.RetryConfig(enabled = true),
                ProviderFailoverPolicy.FailureClass.QUOTA,
                1,
                0L,
                0L
            )
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("nowMs"))
        }
    }

    @Test fun recordAttempt_createsRecord() {
        val record = OptInRetryPolicy.recordAttempt(
            3,
            false,
            ProviderFailoverPolicy.FailureClass.QUOTA,
            50000L
        )
        assertEquals(3, record.attemptNumber)
        assertFalse(record.success)
        assertEquals(ProviderFailoverPolicy.FailureClass.QUOTA, record.failureClass)
        assertEquals(50000L, record.recordedAtMs)
    }

    @Test fun cooldownForAttempt_linearBackoffCapped() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true, minCooldownMs = 1000L, maxCooldownMs = 5000L)
        assertEquals(1000L, OptInRetryPolicy.cooldownForAttempt(1, config))
        assertEquals(2000L, OptInRetryPolicy.cooldownForAttempt(2, config))
        assertEquals(5000L, OptInRetryPolicy.cooldownForAttempt(10, config)) // capped at max
        assertEquals(5000L, OptInRetryPolicy.cooldownForAttempt(100, config)) // capped at max
    }

    @Test fun retryConfig_defaults() {
        val config = OptInRetryPolicy.RetryConfig()
        assertFalse(config.enabled)
        assertEquals(3, config.maxAttempts)
        assertEquals(15L * 60_000L, config.minCooldownMs)
        assertEquals(24L * 60 * 60_000L, config.maxCooldownMs)
    }

    @Test fun retryConfig_invalidMaxAttempts_rejected() {
        try {
            OptInRetryPolicy.RetryConfig(enabled = true, maxAttempts = 0)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("maxAttempts"))
        }
    }
    @Test fun cooldownIsAnEpochTimestampAndRollbackCannotAuthorizeRetry() {
        val config = OptInRetryPolicy.RetryConfig(enabled = true, minCooldownMs = 1_000L, maxCooldownMs = 5_000L)
        val now = 1_800_000_000_000L
        val quota = ProviderFailoverPolicy.FailureClass.QUOTA
        assertEquals(now + 2_000L, OptInRetryPolicy.evaluate(config, quota, 1, 0L, now).nextRetryAtMs)
        assertFalse(OptInRetryPolicy.evaluate(config, quota, 1, now + 1, now).retryAllowed)
        assertFalse(OptInRetryPolicy.evaluate(config, quota, 1, 0L, Long.MAX_VALUE).retryAllowed)
    }
}
