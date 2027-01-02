package dev.clydevibe.term

import dev.clydevibe.env.SessionKind

/**
 * Live quota signal detection from provider output and exit paths.
 *
 * Detects quota exhaustion signals from two sources:
 *  1. Provider output lines classified by [ProviderFailoverPolicy.classify]
 *  2. Provider exit codes (non-zero exit after quota-classified output)
 *
 * Never auto-submits, never auto-retries, never claims progress. All signals are
 * advisory and require explicit owner review before any failover or retry.
 * Fails closed on invalid input.
 */
internal object LiveQuotaSignalDetector {

    /** A detected live quota signal. */
    data class Signal(
        val failureClass: ProviderFailoverPolicy.FailureClass,
        val exitCode: Int?,
        val observedAtMs: Long,
        val sourceKind: SessionKind?,
        /** Bounded advisory text; never raw output, credentials or prompt content. */
        val reason: String?,
    ) {
        init {
            require(observedAtMs > 0L) { "observedAtMs must be positive" }
        }
    }

    /** Result of evaluating whether live quota evidence justifies a failover recommendation. */
    data class Evaluation(
        val quotaExhausted: Boolean,
        val signal: Signal?,
        val recommendation: String,
        /** Always false unless explicitly enabled by owner via OptInRetryPolicy. */
        val autoRetryEnabled: Boolean,
    )

    private const val MAX_AGE_MS = 300_000L // 5 minutes

    /** Classify a provider output line into a failure class, or null if not a failure signal. */
    fun classifyOutputLine(line: String, observedAtMs: Long): Signal? {
        if (line.isBlank() || line.length > 1024 || observedAtMs <= 0L) return null
        val failure = ProviderFailoverPolicy.classify(line)
        if (failure == ProviderFailoverPolicy.FailureClass.UNKNOWN) return null
        return Signal(
            failureClass = failure,
            exitCode = null,
            observedAtMs = observedAtMs,
            sourceKind = null,
            reason = "Classified provider output (${failure.name.lowercase()})",
        )
    }

    /** Record a provider exit result. Quota-classified output plus non-zero exit
     * strengthens the quota signal; clean exit with no prior signal clears it. */
    fun recordExitResult(
        sourceKind: SessionKind,
        exitCode: Int,
        observedAtMs: Long,
        priorSignal: Signal?,
    ): Signal? {
        if (observedAtMs <= 0L || sourceKind == SessionKind.SHELL) return null
        val signal = priorSignal
        if (exitCode != 0 && signal != null && !isStale(signal, observedAtMs) &&
            (signal.sourceKind == null || signal.sourceKind == sourceKind) &&
            signal.failureClass == ProviderFailoverPolicy.FailureClass.QUOTA) {
            return Signal(
                failureClass = ProviderFailoverPolicy.FailureClass.QUOTA,
                exitCode = exitCode,
                observedAtMs = signal.observedAtMs,
                sourceKind = sourceKind,
                reason = "Recent quota-classified output followed by nonzero process exit",
            )
        }
        // Non-quota exit codes do not establish quota exhaustion.
        return if (exitCode != 0) Signal(
            failureClass = classifyExitCode(exitCode),
            exitCode = exitCode,
            observedAtMs = observedAtMs,
            sourceKind = sourceKind,
            reason = "Provider exited with code $exitCode",
        ) else null
    }

    /** Classify process exit status, not HTTP status; signal exits have unknown cause. */
    fun classifyExitCode(exitCode: Int): ProviderFailoverPolicy.FailureClass {
        return when {
            exitCode in 1..126 -> ProviderFailoverPolicy.FailureClass.TOOL
            exitCode == 127 -> ProviderFailoverPolicy.FailureClass.PROVIDER
            else -> ProviderFailoverPolicy.FailureClass.UNKNOWN
        }
    }

    /** Adapt the existing bounded PTY observation; no raw output is copied. */
    fun fromRecent(recent: RecentProviderFailureSignals.Signal?, sourceKind: SessionKind): Signal? {
        if (recent == null || recent.observedAtMs <= 0L || sourceKind == SessionKind.SHELL) return null
        return Signal(recent.failure, null, recent.observedAtMs, sourceKind, null)
    }

    /** Combine a session's bounded output hint with its own recorded process exit. */
    fun fromSessionResult(
        sourceKind: SessionKind,
        exitCode: Int?,
        exitObservedAtMs: Long?,
        recent: RecentProviderFailureSignals.Signal?,
    ): Signal? {
        val prior = fromRecent(recent, sourceKind)
        if (exitCode == null) return prior
        val exitedAt = exitObservedAtMs ?: return null
        return recordExitResult(sourceKind, exitCode, exitedAt, prior)
    }

    /** Evaluate whether accumulated live evidence supports quota exhaustion.
     * Returns advisory only; never auto-executes. */
    fun evaluate(
        nowMs: Long,
        recentSignal: Signal?,
        ownerEnabledAutoRetry: Boolean = false,
    ): Evaluation {
        if (nowMs <= 0L) {
            return Evaluation(false, null, "Invalid timestamp; cannot evaluate.", false)
        }
        val signal = recentSignal?.takeIf {
            nowMs >= it.observedAtMs && nowMs - it.observedAtMs <= MAX_AGE_MS
        }
        val quotaExhausted = signal != null && signal.failureClass == ProviderFailoverPolicy.FailureClass.QUOTA
        val recommendation = when {
            !quotaExhausted -> "No live quota exhaustion signal within 5 minutes."
            signal!!.exitCode != null -> "Live quota signal (exit ${signal.exitCode}) for ${signal.sourceKind?.name ?: "unknown provider"}; owner review required."
            else -> "Live quota signal from provider output; owner review required."
        }
        return Evaluation(
            quotaExhausted = quotaExhausted,
            signal = signal,
            recommendation = recommendation,
            autoRetryEnabled = ownerEnabledAutoRetry && quotaExhausted,
        )
    }

    /** Bounded signal age check. */
    fun isStale(signal: Signal, nowMs: Long): Boolean {
        return nowMs < signal.observedAtMs || nowMs - signal.observedAtMs > MAX_AGE_MS
    }
}
