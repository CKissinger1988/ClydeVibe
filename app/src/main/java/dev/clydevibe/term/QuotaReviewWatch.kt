package dev.clydevibe.term

/** One-shot foreground observation gate. READY asks for owner review; it never starts a handoff. */
internal object QuotaReviewWatch {
    const val TTL_MS = 5 * 60_000L

    data class Watch(
        val sourceTaskRevisionId: String,
        val sessionIdentity: String,
        val armedAtWallMs: Long,
        val armedAtElapsedMs: Long,
        val expiresAtElapsedMs: Long,
    )

    enum class Status { WAIT, READY, DISARMED }

    data class Evaluation(val status: Status, val watch: Watch?, val reason: String)

    fun arm(
        sourceTaskRevisionId: String?,
        sessionIdentity: String?,
        nowWallMs: Long,
        nowElapsedMs: Long,
    ): Watch? {
        val revision = sourceTaskRevisionId?.takeIf { it.isNotBlank() && it.length <= 160 } ?: return null
        val identity = sessionIdentity?.takeIf { it.isNotBlank() && it.length <= 160 } ?: return null
        if (nowWallMs <= 0L || nowElapsedMs < 0L || nowElapsedMs > Long.MAX_VALUE - TTL_MS) return null
        return Watch(revision, identity, nowWallMs, nowElapsedMs, nowElapsedMs + TTL_MS)
    }

    fun evaluate(
        watch: Watch,
        sourceTaskRevisionId: String?,
        sessionIdentity: String?,
        nowWallMs: Long,
        nowElapsedMs: Long,
        taskRevisionAtMs: Long,
        processStartedAtMs: Long,
        foreground: Boolean,
        paused: Boolean,
        activeClaim: Boolean,
        signal: LiveQuotaSignalDetector.Signal?,
        eligibleAlternate: Boolean,
    ): Evaluation {
        fun disarm(reason: String) = Evaluation(Status.DISARMED, null, reason)
        if (watch.sourceTaskRevisionId.isBlank() || watch.sessionIdentity.isBlank() || watch.armedAtWallMs <= 0L ||
            watch.armedAtElapsedMs < 0L || watch.expiresAtElapsedMs != watch.armedAtElapsedMs + TTL_MS)
            return disarm("Watch binding is invalid.")
        if (!foreground) return disarm("Foreground watch ended.")
        if (paused) return disarm("Failover is paused.")
        if (!activeClaim) return disarm("No active tracked owner claim.")
        if (sourceTaskRevisionId != watch.sourceTaskRevisionId || sessionIdentity != watch.sessionIdentity)
            return disarm("Source task or session changed.")
        if (nowWallMs < watch.armedAtWallMs || nowElapsedMs < watch.armedAtElapsedMs)
            return disarm("Clock moved backwards.")
        if (nowElapsedMs >= watch.expiresAtElapsedMs) return disarm("Foreground watch expired.")
        if (taskRevisionAtMs <= 0L || taskRevisionAtMs > nowWallMs || processStartedAtMs <= 0L || processStartedAtMs > nowWallMs)
            return disarm("Task or process timestamp is invalid.")
        val candidate = signal?.takeIf {
            it.failureClass == ProviderFailoverPolicy.FailureClass.QUOTA &&
                it.observedAtMs > maxOf(watch.armedAtWallMs, taskRevisionAtMs, processStartedAtMs) &&
                nowWallMs >= it.observedAtMs && nowWallMs - it.observedAtMs <= TTL_MS
        }
        if (candidate == null) return Evaluation(Status.WAIT, watch, "Waiting for fresh quota evidence.")
        if (!eligibleAlternate) return Evaluation(Status.WAIT, watch, "Quota evidence found; no eligible alternate is available.")
        // Keep the bounded offer revalidatable until the owner explicitly consumes it.
        return Evaluation(Status.READY, watch, "Fresh quota evidence found. Owner review is available.")
    }
}
