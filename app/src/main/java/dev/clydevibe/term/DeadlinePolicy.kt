package dev.clydevibe.term

import dev.clydevibe.env.SessionKind

/** Deadline policy — tracks deadlines with blocked/at-risk states.
 *
 * Deadline instants are defined with explicit UTC offsets. Deadline status
 * informs owner review and priority tracking. Does not infer deadlines or
 * silently change priority — purely advisory metadata.
 *
 * Fails closed on invalid input.
 */
internal object DeadlinePolicy {

  /** A deadline definition. */
  data class Deadline(
    val taskRevisionId: String,
    val deadlineInstantMs: Long,     // epoch ms with UTC offset
    val priority: SessionKind?,      // optional priority agent kind
    val description: String?,        // bounded advisory (<= 128 chars)
    val blockedAtMs: Long?,          // when deadline was blocked, or null
  ) {
    init {
      require(taskRevisionId.isNotBlank()) { "taskRevisionId must not be blank" }
      require(deadlineInstantMs > 0L) { "deadlineInstantMs must be positive" }
      require(blockedAtMs == null || blockedAtMs > 0L) { "blockedAtMs must be positive when set" }
      require(description == null || description.length <= 128) {
        "description must be <= 128 chars"
      }
    }
  }

  /** Deadline status evaluation. */
  data class Evaluation(
    val isPassed: Boolean,
    val timeRemainingMs: Long?,
    val status: Status,
    val reason: String,
  ) {
    init {
      require(reason.isNotBlank()) { "reason must not be blank" }
    }
  }

  /** Deadline status. */
  enum class Status {
    ON_TRACK,     // deadline not yet passed, normal progress
    AT_RISK,      // approaching deadline, owner review recommended
    BLOCKED,      // deadline blocked, explicit review required
    PASSED,       // deadline instant has passed
  }

  /** Evaluate a deadline against current time. */
  fun evaluate(deadline: Deadline, nowMs: Long): Evaluation {
    require(nowMs > 0L) { "nowMs must be positive" }
    val passed = nowMs >= deadline.deadlineInstantMs
    val timeRemaining = if (!passed) deadline.deadlineInstantMs - nowMs else null

    val status = when {
      passed -> Status.PASSED
      deadline.blockedAtMs != null && nowMs - deadline.blockedAtMs > 600_000L -> Status.BLOCKED // 10 min staleness
      timeRemaining != null && timeRemaining < 300_000L -> Status.AT_RISK // less than 5 min
      else -> Status.ON_TRACK
    }

    val reason = when {
      passed -> "Deadline passed at ${deadline.deadlineInstantMs} ms"
      deadline.blockedAtMs != null -> "Deadline blocked since ${deadline.blockedAtMs} ms"
      timeRemaining != null && timeRemaining < 60_000L -> "Deadline approaching in ${timeRemaining / 1000}s"
      timeRemaining != null && timeRemaining < 300_000L -> "Deadline approaching in ${timeRemaining / 1000}s (owner review recommended)"
      else -> "Deadline on track for ${deadline.deadlineInstantMs} ms"
    }

    return Evaluation(
      isPassed = passed,
      timeRemainingMs = timeRemaining,
      status = status,
      reason = reason,
    )
  }
}
