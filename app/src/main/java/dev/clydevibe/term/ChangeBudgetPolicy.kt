package dev.clydevibe.term

import dev.clydevibe.env.SessionKind

/** Change budget policy — owner-configurable limits for files, lines, and project areas.
 *
 * Pauses for review when a limit is reached and shows the measured changes before
 * continuing. Per-project Git path/line thresholds gate IDE recipe steps; broader
 * agent change budgets and live process enforcement remain required. Pure metadata
 * only; no file writing, no Git modification, no process execution.
 *
 * Fails closed on invalid input.
 */
internal object ChangeBudgetPolicy {

  /** A change budget limit. */
  data class Limit(
    val category: String,        // e.g. "files", "lines", "protected-paths"
    val limit: Int,              // maximum allowed
    val description: String?,    // bounded advisory (<= 128 chars)
    val currentCount: Int,       // current count within period
    val periodInstantMs: Long,   // epoch ms when period resets
    val isEnabled: Boolean = true,
  ) {
    init {
      require(limit >= 0) { "limit must be >= 0" }
      require(currentCount >= 0) { "currentCount must be >= 0" }
      require(periodInstantMs > 0L) { "periodInstantMs must be positive" }
      require(description == null || description.length <= 128) {
        "description must be <= 128 chars"
      }
    }
  }

  /** Change budget result. */
  data class Result(
    val withinBudget: Boolean,
    val exceededLimits: List<String>,
    val reason: String,
    val nextResetAtMs: Long?,
  ) {
    init {
      require(reason.isNotBlank()) { "reason must not be blank" }
    }
  }

  /** Evaluate whether the current change counts are within budget. */
  fun evaluate(
    limits: List<Limit>,
    nowMs: Long,
  ): Result {
    val exceeded = mutableListOf<String>()
    val activeLimits = limits.filter { it.isEnabled && nowMs < it.periodInstantMs }
    var budgetWithin = true
    for (limit in activeLimits) {
      if (limit.currentCount > limit.limit) {
        budgetWithin = false
        exceeded.add("${limit.category}: ${limit.currentCount} > ${limit.limit}")
      }
    }

    val nextResetMs = activeLimits.minOfOrNull { it.periodInstantMs }

    return Result(
      withinBudget = budgetWithin,
      exceededLimits = if (exceeded.isNotEmpty()) exceeded else emptyList(),
      reason = when {
        budgetWithin -> "All change budgets within limits."
        exceeded.isNotEmpty() -> "Change budget exceeded: ${exceeded.joinToString(", ")}"
        else -> "Change budget evaluation incomplete."
      },
      nextResetAtMs = nextResetMs,
    )
  }

  /** Check whether a budget period has expired and should reset. */
  fun isPeriodExpired(periodInstantMs: Long, nowMs: Long): Boolean {
    return nowMs >= periodInstantMs
  }
}
