package dev.clydevibe.term

/** Pure metadata for a source session's terminal output slice.
 * Never stores raw command output, credentials or prompt content beyond
 * bounded advisory descriptions. All fields are advisory only; the native
 * CLI remains owner-controlled.
 *
 * Fails closed on invalid input.
 */
internal object SourceSessionEvidence {

  /** A bounded evidence slice from a source session.
   *
   * @param sourceSessionId bounded identifier of the source session
   * @param capturedAtMs    timestamp when the slice was captured
   * @param signalType      type of signal captured (PTY activity, exit code, etc)
   * @param description     bounded advisory description (<= 256 chars)
   */
  data class Slice(
    val taskRevisionId: String,
    val sourceSessionId: String,
    val capturedAtMs: Long,
    val signalType: SignalType,
    /** Bounded advisory description; never raw output, credentials or prompt content. */
    val description: String?,
  ) {
    init {
      require(taskRevisionId.isNotBlank()) { "taskRevisionId must not be blank" }
      require(sourceSessionId.isNotBlank()) { "sourceSessionId must not be blank" }
      require(capturedAtMs > 0L) { "capturedAtMs must be positive" }
      require(description == null || description.length <= 256) {
        "description must be <= 256 chars"
      }
    }
  }

  /** Types of source session signals captured. */
  enum class SignalType {
    PTY_ACTIVITY,
    PROVIDER_EXIT,
    CHECKPOINT_SAVE,
    WINDOWS_RESIZE,
    FAILOVER_TRIGGER,
  }

  /** Result of evaluating source session evidence.
   *
   * @param evidenceAgeMs age of the newest evidence in ms
   * @param conclusion    advisory conclusion string
   */
  data class Evaluation(
    val hasEvidence: Boolean,
    val latestSlice: Slice?,
    val evidenceAgeMs: Long?,
    val conclusion: String,
  ) {
    init {
      require(conclusion.isNotBlank()) { "conclusion must not be blank" }
    }
  }

  private val MAX_AGE_MS = 600_000L // 10 minutes

  /** Record an evidence slice from a source session. */
  fun recordSlice(
    taskRevisionId: String,
    sourceSessionId: String,
    signalType: SignalType,
    capturedAtMs: Long = System.currentTimeMillis(),
    description: String? = null,
  ): Slice {
    return Slice(taskRevisionId, sourceSessionId, capturedAtMs, signalType, description)
  }

  /** Observations from exactly one locally attached PTY, not from the provider API.
   * Do not attribute startup or previous-task output to the current task revision.
   */
  fun fromTransport(
    taskRevisionId: String,
    sourceSessionId: String,
    taskRevisionAtMs: Long,
    processStartedAtMs: Long,
    lastOutputAtMs: Long,
    exitObservedAtMs: Long?,
    nowMs: Long,
  ): List<Slice> {
    if (taskRevisionId.isBlank() || sourceSessionId.isBlank() ||
      taskRevisionAtMs !in 1..nowMs || processStartedAtMs !in 1..nowMs) return emptyList()
    val boundary = maxOf(taskRevisionAtMs, processStartedAtMs)
    fun fresh(at: Long): Boolean = at > boundary && at <= nowMs && nowMs - at <= MAX_AGE_MS
    return buildList {
      if (fresh(lastOutputAtMs)) add(recordSlice(taskRevisionId, sourceSessionId,
        SignalType.PTY_ACTIVITY, lastOutputAtMs))
      if (exitObservedAtMs != null && fresh(exitObservedAtMs)) add(recordSlice(taskRevisionId, sourceSessionId,
        SignalType.PROVIDER_EXIT, exitObservedAtMs))
    }
  }

  /** Evaluate accumulated source session evidence for a task.
   * Returns advisory conclusion only; never auto-advances task state.
   */
  fun evaluate(
    taskRevisionId: String,
    slices: List<Slice>,
    nowMs: Long,
  ): Evaluation {
    require(taskRevisionId.isNotBlank()) { "taskRevisionId must not be blank" }
    require(nowMs > 0L) { "nowMs must be positive" }

    val validSlices = slices.filter {
      it.taskRevisionId == taskRevisionId && nowMs >= it.capturedAtMs && nowMs - it.capturedAtMs <= MAX_AGE_MS
    }

    val newest = validSlices.maxByOrNull { it.capturedAtMs }
    val hasEvidence = newest != null

    val conclusion = when {
      !hasEvidence -> "No recent source session evidence for task $taskRevisionId within 10 minutes."
      newest!!.signalType == SignalType.PROVIDER_EXIT -> "Provider exit observed for task $taskRevisionId; not proof of task completion."
      newest!!.signalType == SignalType.CHECKPOINT_SAVE -> "Checkpoint saved from task $taskRevisionId; owner review recommended."
      newest!!.signalType == SignalType.FAILOVER_TRIGGER -> "Failover triggered from task $taskRevisionId; owner must review session resume."
      else -> "Source session evidence observed for task $taskRevisionId; advisory only."
    }

    val evidenceAgeMs = newest?.let { nowMs - newest.capturedAtMs }

    return Evaluation(hasEvidence, newest, evidenceAgeMs, conclusion)
  }

  /** Check whether an evidence slice is stale (older than 10 minutes). */
  fun isStale(slice: Slice, nowMs: Long): Boolean {
    return nowMs < slice.capturedAtMs || nowMs - slice.capturedAtMs > MAX_AGE_MS
  }
}
