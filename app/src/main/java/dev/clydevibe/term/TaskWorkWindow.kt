package dev.clydevibe.term

import java.time.Instant
import java.time.DateTimeException
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONObject

/** A one-shot window for owner-reviewed task preparation; never schedules a provider call. */
internal object TaskWorkWindow {
    private const val DAY_MS = 86_400_000L
    internal const val MAX_TIME = 253402300799999L // End of year 9999.
    data class Schedule(val earliest: Long? = null, val latest: Long? = null, val deadline: Long? = null)
    enum class Window { OPEN, EARLY, CLOSED, CLOCK_INVALID }
    enum class Deadline { NONE, ON_TRACK, AT_RISK, OVERDUE, COMPLETE }
    data class Review(val window: Window, val deadline: Deadline, val stale: Boolean)
    data class Override(val atMs: Long, val attempt: String, val window: Window, val reason: String)

    fun valid(schedule: Schedule): Boolean =
        listOfNotNull(schedule.earliest, schedule.latest, schedule.deadline).all { it in 1..MAX_TIME } &&
            (schedule.earliest == null || schedule.latest == null || schedule.earliest < schedule.latest)

    fun review(schedule: Schedule, updatedAt: Long, now: Long, blocked: Boolean, complete: Boolean = false): Review {
        val window = when {
            now < updatedAt || now !in 1..MAX_TIME -> Window.CLOCK_INVALID
            schedule.earliest != null && now < schedule.earliest -> Window.EARLY
            schedule.latest != null && now >= schedule.latest -> Window.CLOSED
            else -> Window.OPEN
        }
        val deadline = when {
            complete -> Deadline.COMPLETE
            schedule.deadline == null -> Deadline.NONE
            now >= schedule.deadline -> Deadline.OVERDUE
            blocked || window != Window.OPEN || schedule.deadline - now <= DAY_MS -> Deadline.AT_RISK
            else -> Deadline.ON_TRACK
        }
        return Review(window, deadline, now >= updatedAt && now - updatedAt >= DAY_MS)
    }

    fun parse(value: String): Long? = try {
        OffsetDateTime.parse(value.trim(), DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli()
            .takeIf { it in 1..MAX_TIME }
    } catch (_: DateTimeException) {
        null
    } catch (_: ArithmeticException) {
        null
    }

    fun format(value: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(value).atZone(zone).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

    fun encode(schedule: Schedule): JSONObject = JSONObject().apply {
        schedule.earliest?.let { put("earliest", it) }
        schedule.latest?.let { put("latest", it) }
        schedule.deadline?.let { put("deadline", it) }
    }

    private fun optionalTime(row: JSONObject, key: String): Long? {
        if (!row.has(key)) return null
        return when (val value = row.get(key)) {
            is Int -> value.toLong()
            is Long -> value
            else -> error("Invalid time")
        }
    }
    fun decode(row: JSONObject): Schedule = Schedule(optionalTime(row, "earliest"), optionalTime(row, "latest"),
        optionalTime(row, "deadline")).also { require(valid(it)) }
}
