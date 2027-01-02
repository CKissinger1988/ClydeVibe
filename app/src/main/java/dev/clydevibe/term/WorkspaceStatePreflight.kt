package dev.clydevibe.term

/**
 * Workspace state preflight before failover resume or retry.
 *
 * Checks Git diff state, active sessions, checkpoint age, and workspace identity
 * before allowing automatic resume or retry. Never writes to Git, never modifies
 * workspace files, never claims untracked contents or submodule internals.
 * All results are advisory; owner must review and confirm before proceeding.
 * Fails closed on invalid input.
 */
internal object WorkspaceStatePreflight {

    /** Result of a workspace preflight check. */
    data class PreflightResult(
        val readyForResume: Boolean,
        val reason: String,
        val requiresOwnerReview: Boolean,
        val workspaceChanged: Boolean,
        val checkpointStale: Boolean,
    ) {
        init {
            require(reason.isNotBlank()) { "reason must not be blank" }
        }
    }

    /** Workspace identity captured before failover. */
    data class WorkspaceIdentity(
        val headCommit: String?,       // bounded SHA-1 prefix, or null if unavailable
        val changedPathCount: Int,     // bounded count of changed paths
        val stagedCount: Int,          // bounded count of staged paths
        val trackedCount: Int,         // bounded count of tracked paths with changes
        val capturedAtMs: Long,
    ) {
        init {
            require(capturedAtMs > 0L) { "capturedAtMs must be positive" }
            require(changedPathCount >= 0) { "changedPathCount must be >= 0" }
            require(stagedCount >= 0) { "stagedCount must be >= 0" }
            require(trackedCount >= 0) { "trackedCount must be >= 0" }
        }
    }

    private val MAX_AGE_MS = 300_000L // 5 minutes - workspace state older than this is stale

    /** Evaluate whether the workspace is ready for failover resume/retry.
     * @param identity current workspace identity (from bounded Git helper)
     * @param previousIdentity identity captured before the failover (null if first check)
     * @param activeSessions count of currently active terminal sessions
     * @param checkpointAgeMs age of the retained checkpoint, or -1 if none
     * @param nowMs current time
     */
    fun evaluate(
        identity: WorkspaceIdentity,
        previousIdentity: WorkspaceIdentity?,
        activeSessions: Int,
        checkpointAgeMs: Long,
        nowMs: Long,
    ): PreflightResult {
        require(identity.capturedAtMs > 0L) { "identity.capturedAtMs must be positive" }
        require(nowMs > 0L) { "nowMs must be positive" }
        require(activeSessions >= 0) { "activeSessions must be >= 0" }

        val workspaceChanged = previousIdentity != null && (
            identity.headCommit != previousIdentity.headCommit ||
            identity.changedPathCount != previousIdentity.changedPathCount ||
            identity.stagedCount != previousIdentity.stagedCount ||
            identity.trackedCount != previousIdentity.trackedCount
        )

        // checkpointAgeMs == -1 means "no checkpoint retained" → not stale.
        // Any other negative value means clock rollback → stale.
        val checkpointStale = when {
            checkpointAgeMs == -1L -> false
            checkpointAgeMs < 0L -> true
            else -> checkpointAgeMs > MAX_AGE_MS
        }

        if (identity.headCommit.isNullOrBlank() || isStale(identity, nowMs) ||
            (previousIdentity != null && isStale(previousIdentity, nowMs))) {
            return PreflightResult(false, "Workspace identity is unavailable or stale; refresh before resume.",
                true, workspaceChanged, checkpointStale)
        }

        // Guard 1: workspace changed since preflight capture -> require review
        if (workspaceChanged) {
            return PreflightResult(
                readyForResume = false,
                reason = "Workspace changed since preflight capture (HEAD, staged, tracked or changed-path counts differ); owner must re-review before resume.",
                requiresOwnerReview = true,
                workspaceChanged = true,
                checkpointStale = checkpointStale,
            )
        }

        // Guard 2: checkpoint is stale -> require review
        if (checkpointStale) {
            return PreflightResult(
                readyForResume = false,
                reason = "Checkpoint is stale (older than 5 minutes or clock rollback); owner must refresh before resume.",
                requiresOwnerReview = true,
                workspaceChanged = false,
                checkpointStale = true,
            )
        }

        // Guard 3: no active sessions available for resume -> require review
        if (activeSessions <= 0) {
            return PreflightResult(
                readyForResume = false,
                reason = "No active terminal sessions available for failover resume; owner must start or select a session.",
                requiresOwnerReview = true,
                workspaceChanged = false,
                checkpointStale = false,
            )
        }

        // All guards passed
        return PreflightResult(
            readyForResume = true,
            reason = "Workspace preflight passed; failover resume/retry permitted.",
            requiresOwnerReview = false,
            workspaceChanged = false,
            checkpointStale = false,
        )
    }

    /** Actual bounded helper observations; unlike the synthetic count-only rehearsal, these
     * compare repository and exact tracked/staged/status fingerprints. The start of capture
     * is a conservative observation time; unavailable snapshots never establish readiness.
     */
    data class ObservedSnapshot(val snapshot: HandoffGitSnapshot, val capturedAtMs: Long)

    fun evaluateObserved(
        current: ObservedSnapshot?,
        previous: ObservedSnapshot?,
        activeSessionCount: Int,
        checkpointSavedAtMs: Long?,
        nowMs: Long,
    ): PreflightResult {
        fun fresh(at: Long?) = at != null && at > 0L && at <= nowMs && nowMs - at <= MAX_AGE_MS
        val stale = !fresh(checkpointSavedAtMs)
        val changed = current != null && previous != null && current.snapshot != previous.snapshot
        fun blocked(reason: String) = PreflightResult(false, reason, true, changed, stale)
        if (current == null || !fresh(current.capturedAtMs)) return blocked("Current Git snapshot unavailable or stale.")
        if (previous == null || !fresh(previous.capturedAtMs)) return blocked("No fresh retained baseline; review the current Git snapshot.")
        if (changed) return blocked("Repository or Git fingerprint changed; review the new snapshot.")
        if (stale) return blocked("Checkpoint unavailable, expired or in the future.")
        if (activeSessionCount <= 0) return blocked("No tracked running session is available for review.")
        return PreflightResult(true, "Bounded Git fingerprints match the retained baseline. This does not verify agent state.",
            false, false, false)
    }

    /** Capture a workspace identity from bounded Git helper output.
     * All values are bounded counts; raw paths and diff contents are never retained.
     */
    fun captureIdentity(
        headCommit: String?,
        changedPathCount: Int,
        stagedCount: Int,
        trackedCount: Int,
        capturedAtMs: Long,
    ): WorkspaceIdentity {
        return WorkspaceIdentity(headCommit, changedPathCount, stagedCount, trackedCount, capturedAtMs)
    }

    /** Check whether a workspace identity is stale (older than 5 minutes). */
    fun isStale(identity: WorkspaceIdentity, nowMs: Long): Boolean {
        return nowMs < identity.capturedAtMs || nowMs - identity.capturedAtMs > MAX_AGE_MS
    }
}
