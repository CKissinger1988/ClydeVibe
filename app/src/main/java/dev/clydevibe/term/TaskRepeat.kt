package dev.clydevibe.term

import java.time.Instant
import java.time.DateTimeException
import java.time.ZoneId

/** Calendar-based repeat preview. Each occurrence requires an explicit owner action. */
internal object TaskRepeat {
    enum class Interval(val days: Long) { DAILY(1), WEEKLY(7) }

    fun next(previousStart: Long, interval: Interval, zone: ZoneId): Long? {
        if (previousStart !in 1..TaskWorkWindow.MAX_TIME) return null
        return try {
            Instant.ofEpochMilli(previousStart).atZone(zone).plusDays(interval.days).toInstant().toEpochMilli()
                .takeIf { it > previousStart && it <= TaskWorkWindow.MAX_TIME }
        } catch (_: DateTimeException) {
            null
        } catch (_: ArithmeticException) {
            null
        }
    }

    /** Creates a fresh queued occurrence and clears prior evidence, attempts and approvals. */
    fun create(source: TaskInbox.Entry, start: Long, interval: Interval, zone: ZoneId, now: Long): TaskInbox.Entry? {
        if (source.state != TaskInbox.State.COMPLETE || now <= 0) return null
        val nextStart = next(start, interval, zone) ?: return null
        val delta = nextStart - start
        val schedule = try {
            TaskWorkWindow.Schedule(nextStart, source.schedule.latest?.let { Math.addExact(it, delta) },
                source.schedule.deadline?.let { Math.addExact(it, delta) })
        } catch (_: ArithmeticException) {
            return null
        }
        val entry = TaskInbox.create(source.text, source.priority, now) ?: return null
        var result = TaskInbox.changeSchedule(entry, schedule, now) ?: return null
        for (criterion in source.criteria) result = TaskInbox.addCriterion(result, criterion.description, now) ?: return null
        return result.copy(template = source.template?.let { TaskTemplates.Progress(it.template) },
            requirePrerequisiteArtifacts = source.requirePrerequisiteArtifacts)
    }

    /** Returns the unchanged list when no occurrence can safely be added. */
    fun advance(entries: List<TaskInbox.Entry>, now: Long, zone: ZoneId, dueOnly: Boolean = false): List<TaskInbox.Entry> {
        var updated = entries
        for (source in entries) {
            val interval = source.repeat ?: continue
            val start = source.schedule.earliest ?: continue
            if (source.state != TaskInbox.State.COMPLETE || updated.size >= TaskInbox.MAX_ITEMS) continue
            if (dueOnly && (next(start, interval, zone)?.let { it > now } != false)) continue
            val next = create(source, start, interval, zone, now) ?: continue
            val occurrence = next.copy(repeat = interval, prerequisites = source.prerequisites)
            updated = updated.map { if (it.id == source.id) it.copy(repeat = null) else it } + occurrence
        }
        return updated.takeIf(TaskInbox::validGraph) ?: entries
    }
}
