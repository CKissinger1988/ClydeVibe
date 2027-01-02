package dev.clydevibe.term

/**
 * Task artifact readiness — verifies artifact receipts before task preparation.
 *
 * Before a task with prerequisite artifact requirements is prepared, each direct
 * prerequisite must have a latest attached artifact receipt whose size and SHA-256
 * match a newly selected file. Checks expire after five minutes and are rechecked
 * against the current queue before paste.
 *
 * Never stores file contents, never submits files, never claims file authenticity.
 * Source session identity remains owner-reported.
 * Fails closed on invalid input.
 */
internal object TaskArtifactReadiness {

    /** An artifact receipt reference. */
    data class Receipt(
        val prerequisiteTaskId: String,
        val fileName: String,
        val size: Long,
        val sha256: String,
        val sourceSessionId: String?,
        val recordedAtMs: Long,
    ) {
        init {
            require(prerequisiteTaskId.isNotBlank()) { "prerequisiteTaskId must not be blank" }
            require(fileName.isNotBlank()) { "fileName must not be blank" }
            require(size >= 0L) { "size must be >= 0" }
            require(sha256.matches(Regex("[0-9a-fA-F]{64}"))) { "sha256 must be 64 hex chars" }
            require(recordedAtMs > 0L) { "recordedAtMs must be positive" }
        }
    }

    /** Result of checking artifact readiness for a prerequisite. */
    data class ReadinessResult(
        val prerequisiteTaskId: String,
        val ready: Boolean,
        val reason: String,
        val expiresAtMs: Long?,
    ) {
        init {
            require(reason.isNotBlank()) { "reason must not be blank" }
        }
    }

    private val CHECK_EXPIRY_MS = 300_000L // 5 minutes

    /** Check whether an artifact receipt is ready for a prerequisite task.
     * @param receipt the stored artifact receipt
     * @param selectedFileSize size of the file selected by the owner
     * @param selectedFileSha256 SHA-256 of the file selected by the owner
     * @param nowMs current time
     */
    fun check(
        receipt: Receipt,
        selectedFileSize: Long,
        selectedFileSha256: String,
        nowMs: Long,
    ): ReadinessResult {
        require(receipt.prerequisiteTaskId.isNotBlank()) { "prerequisiteTaskId must not be blank" }
        require(selectedFileSize >= 0L) { "selectedFileSize must be >= 0" }
        require(selectedFileSha256.matches(Regex("[0-9a-fA-F]{64}"))) { "selectedFileSha256 must be 64 hex chars" }
        require(nowMs > 0L) { "nowMs must be positive" }

        // A future receipt timestamp is not evidence of a fresh check. Subtract
        // only after validating ordering to avoid addition overflow as well.
        if (nowMs < receipt.recordedAtMs) {
            return ReadinessResult(
                prerequisiteTaskId = receipt.prerequisiteTaskId,
                ready = false,
                reason = "Artifact receipt timestamp is in the future; recheck before paste.",
                expiresAtMs = null,
            )
        }
        val ageMs = nowMs - receipt.recordedAtMs
        val expiresAtMs = if (Long.MAX_VALUE - receipt.recordedAtMs < CHECK_EXPIRY_MS) {
            Long.MAX_VALUE
        } else {
            receipt.recordedAtMs + CHECK_EXPIRY_MS
        }

        // Check expiry
        if (ageMs > CHECK_EXPIRY_MS) {
            return ReadinessResult(
                prerequisiteTaskId = receipt.prerequisiteTaskId,
                ready = false,
                reason = "Artifact receipt expired at $expiresAtMs ms; recheck before paste.",
                expiresAtMs = expiresAtMs,
            )
        }

        // Check size match
        if (receipt.size != selectedFileSize) {
            return ReadinessResult(
                prerequisiteTaskId = receipt.prerequisiteTaskId,
                ready = false,
                reason = "File size mismatch: receipt ${receipt.size}, selected $selectedFileSize.",
                expiresAtMs = expiresAtMs,
            )
        }

        // Check SHA-256 match
        if (!receipt.sha256.equals(selectedFileSha256, ignoreCase = true)) {
            return ReadinessResult(
                prerequisiteTaskId = receipt.prerequisiteTaskId,
                ready = false,
                reason = "SHA-256 mismatch: receipt does not match selected file.",
                expiresAtMs = expiresAtMs,
            )
        }

        // All checks passed
        return ReadinessResult(
            prerequisiteTaskId = receipt.prerequisiteTaskId,
            ready = true,
            reason = "Artifact receipt verified for ${receipt.prerequisiteTaskId}.",
            expiresAtMs = expiresAtMs,
        )
    }

    /** Check whether a check result has expired. */
    fun isExpired(result: ReadinessResult, nowMs: Long): Boolean {
        val expiresAt = result.expiresAtMs ?: return true
        return nowMs > expiresAt
    }
}
