package dev.clydevibe.term

/** A claim is owner-tracked state, not control over commands typed into a native CLI. */
internal object AgentTaskOwnership {
    data class Assignment(
        val profileId: String,
        val lineage: String?,
        val state: AgentTaskState,
        val processAvailable: Boolean,
    )

    fun owners(assignments: List<Assignment>, lineage: String?): Set<String> {
        if (AgentTaskIdentity.validLineage(lineage) == null) return emptySet()
        return assignments.filter { it.lineage == lineage && it.state == AgentTaskState.IN_PROGRESS && it.processAvailable }
            .map { it.profileId }.toSet()
    }

    fun canClaim(assignments: List<Assignment>, profileId: String?, lineage: String?, processAvailable: Boolean): Boolean =
        processAvailable && profileId != null && AgentTaskIdentity.validLineage(lineage) != null &&
            owners(assignments, lineage).all { it == profileId }

    /** Build failover evidence only from the exact live, tracked source claim. */
    fun failoverState(
        sourceProfileId: String?, lineage: String?, claimAtMs: Long?, nowMs: Long,
        assignments: List<Assignment>, ownerPausedFailover: Boolean,
    ): OwnershipFailoverGuard.OwnershipState? {
        val profile = sourceProfileId?.takeIf { it.matches(Regex("[A-Za-z0-9._-]{1,64}")) } ?: return null
        val task = AgentTaskIdentity.validLineage(lineage) ?: return null
        val claimedAt = claimAtMs?.takeIf { it > 0L && nowMs > 0L && it <= nowMs } ?: return null
        val matching = assignments.count {
            it.profileId == profile && it.lineage == task && it.state == AgentTaskState.IN_PROGRESS && it.processAvailable
        }
        if (matching != 1) return null
        val owners = owners(assignments, task)
        return OwnershipFailoverGuard.OwnershipState(
            lineageId = task,
            ownerClaimed = true,
            claimAtMs = claimedAt,
            hasCompetingClaims = owners.any { it != profile },
            ownerPausedFailover = ownerPausedFailover,
            legacyConflictUnresolved = assignments.any { it.lineage == task &&
                it.state == AgentTaskState.IN_PROGRESS && !it.processAvailable },
            sourceProfileId = profile,
        )
    }
}
