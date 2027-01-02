package dev.clydevibe.ui

import dev.clydevibe.term.AgentTaskIdentity
import dev.clydevibe.term.BuildEnvironmentSnapshot

/** Project an existing IDE observation without claiming unobserved tools or environment flags. */
internal object IdeBuildEnvironmentSnapshot {
    /** Derive only from retained local task history; never infer CI or a process exit from a label. */
    fun outcomeFor(status: String, exitCode: Int?): BuildEnvironmentSnapshot.RunOutcome = when {
        status == "cancelled" -> BuildEnvironmentSnapshot.RunOutcome.CANCELLED
        status == "stopped" -> BuildEnvironmentSnapshot.RunOutcome.STOPPED
        status == "success" && exitCode == 0 -> BuildEnvironmentSnapshot.RunOutcome.SUCCEEDED
        status == "failed" && exitCode != null && exitCode > 0 -> BuildEnvironmentSnapshot.RunOutcome.FAILED
        else -> BuildEnvironmentSnapshot.RunOutcome.UNKNOWN
    }

    fun from(runId: String, startedAt: Long, sample: RunEnvironmentObservation.Sample?,
             ownerReviewed: Boolean = false,
             runOutcome: BuildEnvironmentSnapshot.RunOutcome = BuildEnvironmentSnapshot.RunOutcome.UNKNOWN): BuildEnvironmentSnapshot.Snapshot? {
        if (sample == null || startedAt <= 0) return null
        val lineage = AgentTaskIdentity.create(runId, startedAt) ?: return null
        val versions = BuildEnvironmentSnapshot.tools.associateWith { tool ->
            sample.versions[if (tool == "python3") "python" else tool]
        }
        val target = sample.target?.takeUnless { it == RunEnvironmentObservation.Target.UNSPECIFIED }
            ?.name?.lowercase()
        val snapshot = BuildEnvironmentSnapshot.Snapshot(lineage, versions, target,
            BuildEnvironmentSnapshot.envKeys.associateWith { null },
            if (ownerReviewed) BuildEnvironmentSnapshot.EvidenceTag.OWNER_REVIEWED
            else BuildEnvironmentSnapshot.EvidenceTag.UNKNOWN, runOutcome)
        return snapshot.takeIf { BuildEnvironmentSnapshot.encode(it) != null }
    }

    fun describe(snapshot: BuildEnvironmentSnapshot.Snapshot): String = buildString {
        appendLine("Run lineage: ${snapshot.lineage}")
        appendLine("Declared target: ${snapshot.target ?: "unspecified"}")
        appendLine("Evidence tag: ${snapshot.evidence.name}")
        appendLine("Observed task outcome: ${snapshot.runOutcome.name}")
        appendLine("System tool versions")
        BuildEnvironmentSnapshot.tools.forEach { appendLine("• $it: ${snapshot.tools[it] ?: "unknown"}") }
        appendLine("Environment setting presence")
        BuildEnvironmentSnapshot.envKeys.forEach { key ->
            appendLine("• $key: " + when (snapshot.envPresent[key]) {
                true -> "present"
                false -> "absent"
                null -> "unknown"
            })
        }
        append("Target is owner-declared. Versions describe system observations. Run exit status and CI evidence are separate.")
    }

    fun compare(before: BuildEnvironmentSnapshot.Snapshot, after: BuildEnvironmentSnapshot.Snapshot): String? {
        val diff = BuildEnvironmentSnapshot.compare(before, after) ?: return null
        return buildString {
            appendLine("Same run lineage · observation differences")
            diff.changedTools.forEach { (tool, values) ->
                appendLine("$tool: ${values.first ?: "unknown"} → ${values.second ?: "unknown"}")
            }
            diff.changedFlags.forEach { (key, values) ->
                appendLine("$key: ${values.first ?: "unknown"} → ${values.second ?: "unknown"}")
            }
            if (diff.targetChanged) appendLine("Declared target: ${before.target ?: "unspecified"} → ${after.target ?: "unspecified"}")
            if (diff.isEmpty) appendLine("No changes in recorded fields.")
            append("Differences do not establish the cause of the run result.")
        }
    }
}
