package dev.clydevibe.term

/**
 * Opt-in automatic retry policy for provider failover.
 *
 * Retry is disabled by default. When owner-enables it, automatic retry is allowed
 * only after quota-classified failure, with bounded attempts and cooldown. All retry
 * decisions are advisory; no automatic prompt submission or session launch occurs.
 * Fails closed on invalid input.
 */
internal object OptInRetryPolicy {

    /** Retry configuration. All fields bounded; defaults disabled. */
    data class RetryConfig(
        val enabled: Boolean = false,
        val maxAttempts: Int = 3,
        val minCooldownMs: Long = 15 * 60_000L, // 15 minutes default cooldown
        val maxCooldownMs: Long = 24 * 60 * 60_000L, // 24 hours max
    ) {
        init {
            require(maxAttempts >= 1 && maxAttempts <= 10) { "maxAttempts must be 1..10" }
            require(minCooldownMs > 0L) { "minCooldownMs must be positive" }
            require(maxCooldownMs >= minCooldownMs && maxCooldownMs <= 24 * 60 * 60_000L) { "maxCooldownMs must be between minCooldownMs and 24 hours" }
        }
    }

    /** Result of evaluating whether an automatic retry is permitted. */
    data class RetryDecision(
        val retryAllowed: Boolean,
        val attemptNumber: Int,
        val nextRetryAtMs: Long?,
        val reason: String,
    ) {
        init {
            require(attemptNumber >= 1) { "attemptNumber must be >= 1" }
        }
    }

    /** Result of recording a completed attempt. */
    data class AttemptRecord(
        val attemptNumber: Int,
        val success: Boolean,
        val failureClass: ProviderFailoverPolicy.FailureClass?,
        val recordedAtMs: Long,
    ) {
        init {
            require(attemptNumber >= 1) { "attemptNumber must be >= 1" }
            require(recordedAtMs > 0L) { "recordedAtMs must be positive" }
        }
    }

    /** Evaluate whether an automatic retry is permitted for the given failure.
     * @param config owner-configured retry policy (disabled by default)
     * @param failure the classified failure from provider output/exit
     * @param currentAttempt the number of attempts already made (1-based)
     * @param lastAttemptAtMs timestamp of the last attempt, or 0 if none
     * @param nowMs current time
     */
    fun evaluate(
        config: RetryConfig,
        failure: ProviderFailoverPolicy.FailureClass?,
        currentAttempt: Int,
        lastAttemptAtMs: Long,
        nowMs: Long,
    ): RetryDecision {
        require(currentAttempt >= 1) { "currentAttempt must be >= 1" }
        require(nowMs > 0L) { "nowMs must be positive" }

        // Retry is opt-in; disabled by default.
        if (!config.enabled) {
            return RetryDecision(
                retryAllowed = false,
                attemptNumber = currentAttempt,
                nextRetryAtMs = null,
                reason = "Automatic retry is disabled; owner must opt in.",
            )
        }

        // Only quota-classified failures trigger automatic retry.
        if (failure != ProviderFailoverPolicy.FailureClass.QUOTA) {
            return RetryDecision(
                retryAllowed = false,
                attemptNumber = currentAttempt,
                nextRetryAtMs = null,
                reason = "Automatic retry only applies to quota-exhaustion failures.",
            )
        }

        // Respect max attempts.
        if (currentAttempt >= config.maxAttempts) {
            return RetryDecision(
                retryAllowed = false,
                attemptNumber = currentAttempt,
                nextRetryAtMs = null,
                reason = "Max retry attempts (${config.maxAttempts}) reached.",
            )
        }

        if (lastAttemptAtMs < 0L || lastAttemptAtMs > nowMs || nowMs > Long.MAX_VALUE - config.maxCooldownMs) {
            return RetryDecision(false, currentAttempt, null, "Invalid attempt timestamp or clock; owner review required.")
        }
        // Compare real epoch timestamps, using the previous attempt's bounded cooldown duration.
        val earliestRetry = if (lastAttemptAtMs > 0L) lastAttemptAtMs + cooldownForAttempt(currentAttempt, config) else 0L
        if (nowMs < earliestRetry) {
            return RetryDecision(
                retryAllowed = false,
                attemptNumber = currentAttempt,
                nextRetryAtMs = earliestRetry,
                reason = "Cooldown active; retry not permitted until ${earliestRetry} ms.",
            )
        }

        val nextAttempt = currentAttempt + 1
        val nextRetryAt = nowMs + cooldownForAttempt(nextAttempt, config)
        return RetryDecision(
            retryAllowed = true,
            attemptNumber = nextAttempt,
            nextRetryAtMs = nextRetryAt,
            reason = "Retry permitted for quota exhaustion (attempt $nextAttempt of ${config.maxAttempts}).",
        )
    }

    /** Record a completed attempt for history. */
    fun recordAttempt(
        attemptNumber: Int,
        success: Boolean,
        failureClass: ProviderFailoverPolicy.FailureClass?,
        recordedAtMs: Long,
    ): AttemptRecord {
        return AttemptRecord(attemptNumber, success, failureClass, recordedAtMs)
    }

    /** Compute the bounded cooldown for a given attempt number (linear backoff, capped). */
    fun cooldownForAttempt(attemptNumber: Int, config: RetryConfig): Long {
        require(attemptNumber >= 1) { "attemptNumber must be >= 1" }
        // Linear backoff: attempt 1 = minCooldown, attempt 2 = 2*minCooldown, etc., capped at max.
        val backoff = config.minCooldownMs * attemptNumber
        return backoff.coerceAtMost(config.maxCooldownMs)
    }
}
