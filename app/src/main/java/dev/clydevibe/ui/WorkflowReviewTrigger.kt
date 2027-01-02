package dev.clydevibe.ui

/** Triggers create review reminders only. They never run commands or resume a workflow. */
internal object WorkflowReviewTrigger {
    enum class Kind(val label: String) {
        SCHEDULED("Scheduled review"), BUILD_SUCCESS("After standalone successful build"),
        BUILD_FAILURE("After standalone failed build"), TEST_SUCCESS("After standalone successful test"),
        TEST_FAILURE("After standalone failed test"), TASK_FAILURE("After any standalone task failure"),
        TASK_SUCCESS("After any standalone task success"),
        INSTRUMENTATION_SUCCESS("After reported instrumentation pass"),
        INSTRUMENTATION_FAILURE("After reported instrumentation failure")
    }
    data class Trigger(val kind: Kind, val dueAt: Long? = null) {
        fun isDue(now: Long): Boolean = dueAt?.let { it > 0 && now >= it } == true
        fun afterTask(task: String, exitCode: Int?, error: String?, standalone: Boolean, now: Long): Trigger {
            // Process exit codes are non-negative. Negative sentinels mean the runner did
            // not capture a definitive outcome and must not arm a success/failure trigger.
            if (!standalone || error != null || exitCode == null || exitCode < 0 || dueAt != null || now <= 0) return this
            val matched = when (kind) {
                Kind.SCHEDULED -> false
                Kind.BUILD_SUCCESS -> task == "build" && exitCode == 0
                Kind.BUILD_FAILURE -> task == "build" && exitCode != 0
                Kind.TEST_SUCCESS -> task == "test" && exitCode == 0
                Kind.TEST_FAILURE -> task == "test" && exitCode != 0
                Kind.TASK_FAILURE -> task in WorkflowRecipe.allowed && exitCode != 0
                Kind.TASK_SUCCESS -> task in WorkflowRecipe.allowed && exitCode == 0
                Kind.INSTRUMENTATION_SUCCESS -> task == "instrumentation" && exitCode == 0
                Kind.INSTRUMENTATION_FAILURE -> task == "instrumentation" && exitCode == 1
            }
            return if (matched) copy(dueAt = now) else this
        }
        /** A schedule is one-shot; event triggers rearm after a review is acknowledged. */
        fun acknowledge(): Trigger? = if (kind == Kind.SCHEDULED) null else copy(dueAt = null)
    }

    /** Only the managed instrumentation helper's complete metadata-only summary qualifies.
     * This observes the helper's reported outcome, not an independent test attestation.
     */
    fun instrumentationEvent(output: String, exitCode: Int?, error: String?): Int? {
        if (error != null || output.length > 4096 || (exitCode != 0 && exitCode != 1)) return null
        val rows = output.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (rows.size != 5 || rows[2] != "Instrumentation target check: CONFIRMED" ||
            !rows[3].startsWith("Instrumentation report: /") || !rows[3].endsWith("_instrument.txt") ||
            !rows[4].matches(Regex("Instrumentation report SHA-256: [0-9a-f]{64}"))) return null
        val count = rows[1].removePrefix("Instrumentation reported tests: ").toIntOrNull() ?: return null
        if (rows[1] != "Instrumentation reported tests: $count" || count !in 0..999999) return null
        return when {
            exitCode == 0 && rows[0] == "Instrumentation outcome: PASSED" && count > 0 -> 0
            exitCode == 1 && rows[0] == "Instrumentation outcome: FAILED" && count == 0 -> 1
            else -> null
        }
    }

    fun restore(kind: String, dueAt: Long?): Trigger? {
        val parsed = Kind.entries.firstOrNull { it.name == kind } ?: return null
        if (dueAt != null && dueAt <= 0 || parsed == Kind.SCHEDULED && dueAt == null) return null
        return Trigger(parsed, dueAt)
    }

    fun schedule(now: Long, minutes: Int): Trigger? {
        if (now <= 0 || minutes !in 1..10080) return null
        val delay = minutes * 60_000L
        if (now > Long.MAX_VALUE - delay) return null
        return Trigger(Kind.SCHEDULED, now + delay)
    }
}
