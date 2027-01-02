package dev.clydevibe.term

/**
 * Ownership guard for automatic failover decisions.
 *
 * Enforces that automatic failover/retry only proceeds when:
 *  1. The task has a single active tracked owner (claim/lease)
 *  2. No competing claims exist
 *  3. The owner has not paused failover
 *  4. Legacy conflicts are resolved before proceeding
 *
 * Never auto-claims, never auto-releases, never modifies native CLI state.
 * All enforcement is advisory metadata; native CLI remains owner-controlled.
 * Fails closed on invalid input.
 */
internal object OwnershipFailoverGuard {

    /** Result of an ownership check for failover eligibility. */
    data class OwnershipCheck(
        val failoverAllowed: Boolean,
        val reason: String,
        val requiresOwnerReview: Boolean,
    ) {
        init {
            require(reason.isNotBlank()) { "reason must not be blank" }
        }
    }

    /** Ownership state of a tracked task lineage. */
    data class OwnershipState(
        val lineageId: String,
        val ownerClaimed: Boolean,
        val claimAtMs: Long?,
        val hasCompetingClaims: Boolean,
        val ownerPausedFailover: Boolean,
        val legacyConflictUnresolved: Boolean,
        val sourceProfileId: String? = null,
    ) {
        init {
            require(lineageId.isNotBlank()) { "lineageId must not be blank" }
        }
    }

    /** Check whether automatic failover is permitted given the ownership state.
     * Returns failoverAllowed=false if any guard blocks it.
     */
    fun check(state: OwnershipState): OwnershipCheck {
        require(state.lineageId.isNotBlank()) { "lineageId must not be blank" }

        // Guard 1: no active owner claim -> cannot auto-failover (owner must claim first)
        if (!state.ownerClaimed || state.claimAtMs == null || state.claimAtMs <= 0L ||
            state.sourceProfileId.isNullOrBlank() || !isValidLineageId(state.lineageId)) {
            return OwnershipCheck(
                failoverAllowed = false,
                reason = "No active owner claim for lineage ${state.lineageId}; owner must claim before automatic failover.",
                requiresOwnerReview = true,
            )
        }

        // Guard 2: competing claims exist -> blocked until resolved
        if (state.hasCompetingClaims) {
            return OwnershipCheck(
                failoverAllowed = false,
                reason = "Competing owner claims exist for lineage ${state.lineageId}; resolve conflicts before automatic failover.",
                requiresOwnerReview = true,
            )
        }

        // Guard 3: owner explicitly paused failover
        if (state.ownerPausedFailover) {
            return OwnershipCheck(
                failoverAllowed = false,
                reason = "Owner has paused automatic failover for lineage ${state.lineageId}.",
                requiresOwnerReview = true,
            )
        }

        // Guard 4: unresolved legacy conflict
        if (state.legacyConflictUnresolved) {
            return OwnershipCheck(
                failoverAllowed = false,
                reason = "Unresolved legacy conflict for lineage ${state.lineageId}; review before automatic failover.",
                requiresOwnerReview = true,
            )
        }

        // All guards passed
        return OwnershipCheck(
            failoverAllowed = true,
            reason = "Ownership guard passed for lineage ${state.lineageId}; automatic failover permitted.",
            requiresOwnerReview = false,
        )
    }

    /** Validate that a lineage ID is well-formed for ownership tracking. */
    fun isValidLineageId(lineageId: String): Boolean {
        return lineageId.isNotBlank() && lineageId.length <= 128 &&
            lineageId.all { it.isLetterOrDigit() || it == '-' || it == '_' || it == ':' }
    }
}
