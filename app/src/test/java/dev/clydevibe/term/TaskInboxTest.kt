package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import org.junit.Assert.*
import org.junit.Test

class TaskInboxTest {
    @Test fun queuePreparationAndReceiptRequireExactAttemptAndNoAutomaticReplay() {
        val item = TaskInbox.create("Review the tests", TaskInbox.Priority.HIGH, 100)!!
        val edited = TaskInbox.edit(item, "Review focused tests", TaskInbox.Priority.NORMAL, 110)!!
        val preparing = TaskInbox.prepare(edited, SessionKind.CODEX, 120)!!
        assertNull(TaskInbox.prepare(preparing, SessionKind.CLAUDE, 130))
        assertNull(TaskInbox.edit(preparing, "Different", TaskInbox.Priority.LOW, 130))
        assertNull(TaskInbox.receipt(preparing, "wrong", true, 130))
        assertNull(TaskInbox.requeue(preparing, 130))
        val restored = TaskInbox.decode(TaskInbox.encode(listOf(preparing)))!!.single()
        assertEquals(preparing, restored)
        val uncertain = TaskInbox.receipt(restored, restored.attempt!!, false, 140)!!
        assertEquals(TaskInbox.State.UNCONFIRMED, uncertain.state)
        val requeued = TaskInbox.requeue(uncertain, 150)!!
        assertEquals(TaskInbox.State.QUEUED, requeued.state)
        assertNotEquals(preparing.attempt, TaskInbox.prepare(requeued, SessionKind.CODEX, 160)!!.attempt)
    }

    @Test fun rejectsControlSecretOversizeAndCorruptData() {
        for (text in listOf("", "run\nsecond", "password=private", "a".repeat(TaskInbox.MAX_TEXT + 1))) {
            assertNull(TaskInbox.create(text, TaskInbox.Priority.LOW, 100))
        }
        val item = TaskInbox.create("Review", TaskInbox.Priority.LOW, 100)!!
        assertNull(TaskInbox.prepare(item, SessionKind.SHELL, 200))
        assertNull(TaskInbox.decode("broken"))
        assertTrue(runCatching { TaskInbox.encode(listOf(item, item)) }.isFailure)
        val encoded = TaskInbox.encode(listOf(item))
        assertNull(TaskInbox.decode(encoded.replace("QUEUED", "PREPARED")))
    }

    @Test fun artifactPrerequisitesRequireFreshExactChecksAndPreserveCompletionGate() {
        val source = TaskInbox.create("Produce report", TaskInbox.Priority.NORMAL, 100)!!
        val receipt = TaskArtifactReceipt.Receipt(TaskArtifactReceipt.Kind.REPORT, "session-1", "a".repeat(64), 12, 110)
        val attached = TaskInbox.addArtifact(source, receipt)!!
        val complete = TaskInbox.complete(attached, 120)!!
        val target = TaskInbox.create("Review report", TaskInbox.Priority.NORMAL, 100)!!
        val linked = TaskInbox.changeDependencies(listOf(complete, target), target, setOf(complete.id), 130)!!
        val gated = TaskInbox.requireArtifacts(linked, true, 140)!!
        val entries = listOf(complete, gated)
        val requirement = TaskInbox.artifactRequirements(entries, gated)!!.single()
        val check = TaskInbox.ArtifactCheck(requirement, 150)
        assertEquals(entries, TaskInbox.decode(TaskInbox.encode(entries)))
        assertNull(TaskInbox.prepare(gated, SessionKind.CODEX, 160, entries))
        assertNotNull(TaskInbox.prepare(gated, SessionKind.CODEX, 160, entries, verifiedArtifacts = listOf(check)))
        assertNull(TaskInbox.prepare(gated, SessionKind.CODEX, 149, entries, verifiedArtifacts = listOf(check)))
        assertNull(TaskInbox.prepare(gated, SessionKind.CODEX, 151 + TaskInbox.ARTIFACT_CHECK_MAX_AGE_MS, entries, verifiedArtifacts = listOf(check)))
        val changed = complete.copy(artifacts = listOf(receipt.copy(digest = "b".repeat(64))))
        assertNull(TaskInbox.prepare(gated, SessionKind.CODEX, 160, listOf(changed, gated), verifiedArtifacts = listOf(check)))
        val missing = complete.copy(artifacts = emptyList())
        assertNull(TaskInbox.artifactRequirements(listOf(missing, gated), gated))
        assertNull(TaskInbox.prepare(gated, SessionKind.CODEX, 160, listOf(missing, gated), verifiedArtifacts = listOf(check)))
        val incomplete = complete.copy(state = TaskInbox.State.QUEUED)
        assertNull(TaskInbox.prepare(gated, SessionKind.CODEX, 160, listOf(incomplete, gated), verifiedArtifacts = listOf(check)))
    }

    @Test fun portableRequirementsSurviveWithoutExportingEvidence() {
        val task = TaskInbox.requireArtifacts(TaskInbox.create("Review", TaskInbox.Priority.NORMAL, 100)!!, true, 110)!!
        val rows = PortableTaskMetadata.select(listOf(task), setOf(task.id), false)!!
        val imported = PortableTaskMetadata.instantiate(PortableTaskMetadata.decode(PortableTaskMetadata.encode(rows))!!, 200)!!.single()
        assertTrue(imported.requirePrerequisiteArtifacts)
        assertTrue(imported.artifacts.isEmpty())
        assertNotEquals(task.id, imported.id)
    }

    @Test fun schedulePolicyBlocksPreparationOutsideWorkWindow() {
        val window = SchedulePolicy.WorkWindow(
            startInstantMs = 2000L, endInstantMs = 3600000L,
            dayOfWeek = 0, description = "Morning session", repeat = null)
        val item = TaskInbox.create("Scheduled review", TaskInbox.Priority.NORMAL, 500)!!
        val withSchedule = item.copy(schedulePolicy = window, updatedAt = 1500)
        // Before window start: schedule policy blocks preparation
        assertNull(TaskInbox.prepare(withSchedule, SessionKind.CODEX, 1500))
        // Inside window: preparation allowed
        val inside = TaskInbox.prepare(withSchedule, SessionKind.CODEX, 2500)!!
        assertEquals(TaskInbox.State.PREPARING, inside.state)
        // After exclusive end: blocked again by schedule policy
        assertNull(TaskInbox.prepare(withSchedule, SessionKind.CODEX, 3600000L))
    }

    @Test fun schedulePolicyRoundTripsThroughEncodeDecode() {
        val window = SchedulePolicy.WorkWindow(
            startInstantMs = 1000L, endInstantMs = 7200000L,
            dayOfWeek = 2, description = "Tuesday session", repeat = SchedulePolicy.RepeatRule.WEEKLY)
        val item = TaskInbox.create("Weekly review", TaskInbox.Priority.HIGH, 500)!!
        val withSchedule = item.copy(schedulePolicy = window, updatedAt = 2000)
        val encoded = TaskInbox.encode(listOf(withSchedule))
        val decodedList = TaskInbox.decode(encoded)
        assertNotNull(decodedList)
        assertEquals(1, decodedList!!.size)
        val decoded = decodedList.single()
        assertNotNull(decoded.schedulePolicy)
        assertEquals(window.startInstantMs, decoded.schedulePolicy!!.startInstantMs)
        assertEquals(window.endInstantMs, decoded.schedulePolicy!!.endInstantMs)
        assertEquals(window.dayOfWeek, decoded.schedulePolicy!!.dayOfWeek)
        assertEquals(window.description, decoded.schedulePolicy!!.description)
        assertEquals(window.repeat, decoded.schedulePolicy!!.repeat)
    }

    @Test fun deadlinePolicyEvaluationIsAdvisoryAndRoundTrips() {
        val deadline = DeadlinePolicy.Deadline(
            taskRevisionId = "rev-1", deadlineInstantMs = 400000L,
            priority = SessionKind.CODEX, description = "End of day review", blockedAtMs = null)
        val item = TaskInbox.create("Deadline task", TaskInbox.Priority.NORMAL, 100)!!
        val withDeadline = item.copy(deadlinePolicy = deadline, updatedAt = 400000)
        // Advisory: preparation not blocked by deadline status
        val prepared = TaskInbox.prepare(withDeadline, SessionKind.CODEX, 400000)!!
        assertEquals(TaskInbox.State.PREPARING, prepared.state)
        // Evaluation returns ON_TRACK when far from deadline
        val eval = TaskInbox.deadlineEvaluation(prepared, 1000)!!
        assertEquals(DeadlinePolicy.Status.ON_TRACK, eval.status)
        assertFalse(eval.isPassed)
        // Round trip preserves deadline policy
        val encoded = TaskInbox.encode(listOf(prepared))
        val decodedList = TaskInbox.decode(encoded)
        assertNotNull(decodedList)
        assertEquals(1, decodedList!!.size)
        val decoded = decodedList.single()
        assertNotNull(decoded.deadlinePolicy)
        assertEquals(deadline.taskRevisionId, decoded.deadlinePolicy!!.taskRevisionId)
        assertEquals(deadline.deadlineInstantMs, decoded.deadlinePolicy!!.deadlineInstantMs)
        assertEquals(deadline.priority, decoded.deadlinePolicy!!.priority)
        assertEquals(deadline.description, decoded.deadlinePolicy!!.description)
    }

    @Test fun changeBudgetEvaluationReportsExceededLimits() {
        val limits = listOf(
            ChangeBudgetPolicy.Limit("files", 5, null, 3, 20000),
            ChangeBudgetPolicy.Limit("lines", 100, null, 150, 20000))
        val result = TaskInbox.changeBudgetEvaluation(limits, 10000)
        assertFalse(result.withinBudget)
        assertTrue(result.exceededLimits.any { it.contains("lines") })
        assertFalse(result.exceededLimits.any { it.contains("files") })
        val within = TaskInbox.changeBudgetEvaluation(
            listOf(ChangeBudgetPolicy.Limit("files", 5, null, 3, 20000)), 10000)
        assertTrue(within.withinBudget)
        assertTrue(within.exceededLimits.isEmpty())
    }

    @Test fun changeBudgetRoundTripsThroughEncodeDecode() {
        val budget = ChangeBudgetPolicy.Limit(
            category = "lines", limit = 200, description = "Recipe step budget",
            currentCount = 50, periodInstantMs = 30000, isEnabled = true)
        val item = TaskInbox.create("Budget task", TaskInbox.Priority.NORMAL, 100)!!
        val withBudget = item.copy(changeBudget = budget, updatedAt = 31000)
        val encoded = TaskInbox.encode(listOf(withBudget))
        val decodedList = TaskInbox.decode(encoded)
        assertNotNull(decodedList)
        assertEquals(1, decodedList!!.size)
        val decoded = decodedList.single()
        assertNotNull(decoded.changeBudget)
        assertEquals(budget.category, decoded.changeBudget!!.category)
        assertEquals(budget.limit, decoded.changeBudget!!.limit)
        assertEquals(budget.currentCount, decoded.changeBudget!!.currentCount)
        assertEquals(budget.periodInstantMs, decoded.changeBudget!!.periodInstantMs)
        assertEquals(budget.isEnabled, decoded.changeBudget!!.isEnabled)
        assertEquals(budget.description, decoded.changeBudget!!.description)
    }
}
