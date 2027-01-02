package dev.clydevibe.term

import java.time.Instant
import java.time.DateTimeException
import java.time.LocalDate
import java.time.ZoneId

/** Schedule policy — manages scheduled work windows for queued tasks.
 *
 * Supports owner-entered one-shot work windows (inclusive start, exclusive end)
 * and deadline instants with explicit UTC offsets. Rules persist and advance
 * completed tasks to fresh queued occurrences while the terminal service runs.
 * Background delivery outside service lifetime and portable repeat rules remain
 * required; this module is purely advisory metadata.
 *
 * Fails closed on invalid input.
 */
internal object SchedulePolicy {

  /** A work window definition. */
  data class WorkWindow(
    val startInstantMs: Long,     // inclusive start time (epoch ms with UTC offset)
    val endInstantMs: Long,       // exclusive end time (epoch ms with UTC offset)
    val dayOfWeek: Int,           // 1=Monday .. 7=Sunday, or 0 for daily
    val description: String?,     // bounded advisory description (<= 128 chars)
    val repeat: RepeatRule?,
  ) {
    init {
      require(startInstantMs > 0L) { "startInstantMs must be positive" }
      require(endInstantMs > startInstantMs) { "endInstantMs must be > startInstantMs" }
      require(dayOfWeek >= 0 && dayOfWeek <= 7) { "dayOfWeek must be 1..7 daily, or 0" }
      require(description == null || description.length <= 128) {
        "description must be <= 128 chars"
      }
    }
  }

  /** Repeat rule for scheduled tasks. */
  enum class RepeatRule {
    NONE,          // one-shot
    DAILY,         // every day
    WEEKLY,        // same day-of-week each week
    MONTHLY,       // same day-of-month each month
  }

  /** Result of evaluating whether a task may start at the given time. */
  data class StartEvaluation(
    val allowed: Boolean,
    val reason: String,
    val nextEligibleAtMs: Long?, // earliest time task may start
  ) {
    init {
      require(reason.isNotBlank()) { "reason must not be blank" }
    }
  }

  /** Evaluate an explicit window and local-calendar recurrences without preceding its anchor. */
  fun evaluateStart(window: WorkWindow?, nowMs: Long): StartEvaluation {
    if (window == null || nowMs !in 1..TaskWorkWindow.MAX_TIME ||
      window.endInstantMs > TaskWorkWindow.MAX_TIME) return StartEvaluation(false, "No valid work window or clock.", null)
    if (nowMs < window.startInstantMs) return StartEvaluation(false,
      "Current time outside scheduled work window.", window.startInstantMs)
    val repeat = window.repeat ?: RepeatRule.NONE
    if (nowMs < window.endInstantMs) return StartEvaluation(true,
      if (repeat == RepeatRule.NONE) "Within one-shot work window." else "Within scheduled work window.", null)
    if (repeat == RepeatRule.NONE) return StartEvaluation(false, "Current time outside scheduled work window.", null)
    if (repeat == RepeatRule.WEEKLY && window.dayOfWeek !in 1..7) return StartEvaluation(false,
      "Invalid weekly work window.", null)
    // Use the device local calendar and original anchor time. Preserve the elapsed duration;
    // do not assume a calendar day always has exactly 24 hours.
    return try {
      val zone = ZoneId.systemDefault()
      val anchor = Instant.ofEpochMilli(window.startInstantMs).atZone(zone)
      val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
      val duration = window.endInstantMs - window.startInstantMs
      fun monthly(date: LocalDate): LocalDate = date.withDayOfMonth(minOf(anchor.dayOfMonth, date.lengthOfMonth()))
      fun at(date: LocalDate): Long = date.atTime(anchor.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
      fun previous(date: LocalDate): LocalDate = when (repeat) {
        RepeatRule.DAILY -> date.minusDays(1)
        RepeatRule.WEEKLY -> date.minusWeeks(1)
        RepeatRule.MONTHLY -> monthly(date.withDayOfMonth(1).minusMonths(1))
        RepeatRule.NONE -> date
      }
      fun next(date: LocalDate): LocalDate = when (repeat) {
        RepeatRule.DAILY -> date.plusDays(1)
        RepeatRule.WEEKLY -> date.plusWeeks(1)
        RepeatRule.MONTHLY -> monthly(date.withDayOfMonth(1).plusMonths(1))
        RepeatRule.NONE -> date
      }
      var currentDate = when (repeat) {
        RepeatRule.DAILY -> today
        RepeatRule.WEEKLY -> today.minusDays(((today.dayOfWeek.value - window.dayOfWeek + 7) % 7).toLong())
        RepeatRule.MONTHLY -> monthly(today)
        RepeatRule.NONE -> today
      }
      if (at(currentDate) > nowMs) currentDate = previous(currentDate)
      val current = at(currentDate)
      if (current >= window.startInstantMs && current <= nowMs && nowMs - current < duration) {
        StartEvaluation(true, "Within scheduled work window.", null)
      } else {
        val upcoming = at(next(currentDate)).takeIf { it > nowMs && it >= window.startInstantMs && it <= TaskWorkWindow.MAX_TIME }
        StartEvaluation(false, "Current time outside scheduled work window.", upcoming)
      }
    } catch (_: DateTimeException) {
      StartEvaluation(false, "Work window recurrence could not be evaluated.", null)
    } catch (_: ArithmeticException) {
      StartEvaluation(false, "Work window recurrence could not be evaluated.", null)
    }
  }

  /** Check whether a deadline instant has passed. */
  fun isDeadlinePassed(deadlineInstantMs: Long, nowMs: Long): Boolean {
    return nowMs >= deadlineInstantMs
  }

  /** Result of deadline evaluation. */
  data class DeadlineResult(
    val isPassed: Boolean,
    val timeRemainingMs: Long?,
    val message: String,
  )
}
