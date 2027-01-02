package dev.clydevibe.term

/**
 * Task progress evidence — links observed progress signals to task outcomes.
 *
 * Progress evidence is purely advisory: observed terminal activity, checkpoint
 * creation, or provider responses are clues, not proof of task completion or
 * successful execution. Never auto-advances task state, never submits prompts,
 * never claims agent processing.
 *
 * Fails closed on invalid input.
 */
internal object TaskProgressEvidence {

    /** A single observed progress signal. */
    data class Signal(
        val taskRevisionId: String,
        val signalType: SignalType,
        val observedAtMs: Long,
        /** Bounded advisory description; never raw output, credentials or prompt content. */
        val description: String?,
    ) {
        init {
            require(taskRevisionId.isNotBlank()) { "taskRevisionId must not be blank" }
            require(observedAtMs > 0L) { "observedAtMs must be positive" }
            require(description == null || description.length <= 512) { "description must be <= 512 chars" }
        }
    }

    /** Type of progress signal observed. */
    enum class SignalType {
        TERMINAL_ACTIVITY,   // PTY output observed
        CHECKPOINT_CREATED,  // owner checkpoint saved
        PROVIDER_RESPONSE,   // provider responded to a prompt
        TASK_UPDATED,        // task metadata changed
        WORKSPACE_MOVED,     // workspace changed
        RECOVERY_FAILED,     // recovery launch failed
    }

    /** Result of evaluating progress evidence for a task. */
    data class Evaluation(
        val hasEvidence: Boolean,
        val latestSignal: Signal?,
        val evidenceAgeMs: Long?,
        val conclusion: String,
    ) {
        init {
            require(conclusion.isNotBlank()) { "conclusion must not be blank" }
        }
    }

    private val MAX_AGE_MS = 600_000L // 10 minutes

    /** Record a progress signal. */
    fun recordSignal(
        taskRevisionId: String,
        signalType: SignalType,
        observedAtMs: Long,
        description: String? = null,
    ): Signal {
        return Signal(taskRevisionId, signalType, observedAtMs, description)
    }

    /** Evaluate progress evidence for a task.
     * Returns advisory conclusion only; never auto-advances task state. */
    fun evaluate(
        taskRevisionId: String,
        signals: List<Signal>,
        nowMs: Long,
    ): Evaluation {
        require(taskRevisionId.isNotBlank()) { "taskRevisionId must not be blank" }
        require(nowMs > 0L) { "nowMs must be positive" }

        val validSignals = signals.filter {
            it.taskRevisionId == taskRevisionId &&
            nowMs >= it.observedAtMs &&
            nowMs - it.observedAtMs <= MAX_AGE_MS
        }

        val latest = validSignals.maxByOrNull { it.observedAtMs }
        val hasEvidence = latest != null

        val conclusion = when {
            !hasEvidence -> "No recent progress evidence for task $taskRevisionId within 10 minutes."
            latest!!.signalType == SignalType.CHECKPOINT_CREATED -> "Checkpoint created for task $taskRevisionId; owner review recommended."
            latest.signalType == SignalType.PROVIDER_RESPONSE -> "Provider response observed for task $taskRevisionId; not proof of task completion."
            latest.signalType == SignalType.TERMINAL_ACTIVITY -> "Terminal activity observed for task $taskRevisionId; not proof of agent processing."
            latest.signalType == SignalType.RECOVERY_FAILED -> "Recovery failure observed for task $taskRevisionId; this is not evidence of progress."
            latest.signalType == SignalType.TASK_UPDATED -> "Task metadata changed for task $taskRevisionId; this is not evidence of progress."
            latest.signalType == SignalType.WORKSPACE_MOVED -> "Workspace changed for task $taskRevisionId; this is not evidence of progress."
            else -> "Progress signal observed for task $taskRevisionId; advisory only."
        }

        val evidenceAgeMs = latest?.let { nowMs - it.observedAtMs }

        return Evaluation(
            hasEvidence = hasEvidence,
            latestSignal = latest,
            evidenceAgeMs = evidenceAgeMs,
            conclusion = conclusion,
        )
    }

    /** Check whether a signal is stale (older than 10 minutes). */
    fun isStale(signal: Signal, nowMs: Long): Boolean {
        return nowMs < signal.observedAtMs || nowMs - signal.observedAtMs > MAX_AGE_MS
    }
}
