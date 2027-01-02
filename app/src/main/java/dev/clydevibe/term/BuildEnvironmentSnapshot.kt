package dev.clydevibe.term

import org.json.JSONObject

/**
 * A bounded, metadata-only snapshot of the build environment at a task revision.
 *
 * Captures tool names plus sanitized version strings (allowlisted tools only), a declared build
 * target, and PRESENCE-ONLY flags for a small allowlist of nonsecret environment setting keys.
 * Never retains environment values, paths, credentials, command output, or arbitrary env dumps.
 * All input is strictly validated; malformed or unbounded input fails closed (returns null).
 */
internal object BuildEnvironmentSnapshot {
    /** The only tool names a snapshot may record. */
    val tools = listOf("java", "gradle", "node", "python3", "git", "adb")

    /** The only nonsecret environment setting keys a snapshot may record (presence only). */
    val envKeys = listOf("JAVA_HOME", "ANDROID_HOME", "ANDROID_SDK_ROOT")

    private val versionPattern = Regex("[0-9]{1,5}(\\.[0-9]{1,5}){0,3}")
    private val targetPattern = Regex("[A-Za-z0-9._/-]{1,80}")
    private val maxSnapshotSize = 4096

    /** Result evidence tag. Bounded; never fabricates live results. */
    enum class EvidenceTag { UNKNOWN, CI_PASSED, CI_FAILED, OWNER_REVIEWED }
    /** Locally observed task-process outcome, kept separate from CI/review evidence. */
    enum class RunOutcome { UNKNOWN, SUCCEEDED, FAILED, CANCELLED, STOPPED }

    /**
     * A metadata-only build environment snapshot.
     *
     * @param lineage a valid task revision lineage from [AgentTaskIdentity.validLineage]
     * @param tools tool name to sanitized version string, or null when the tool was not observed
     * @param target declared build target (e.g. Android API/ABI), or null when undeclared
     * @param envPresent presence-only flags for allowlisted env keys (never their values)
     * @param evidence result evidence tag linking this snapshot to task evidence
     */
    data class Snapshot(
        val lineage: String,
        val tools: Map<String, String?>,
        val target: String?,
        val envPresent: Map<String, Boolean?>,
        val evidence: EvidenceTag,
        val runOutcome: RunOutcome = RunOutcome.UNKNOWN,
    )

    /** Bounded comparison between two snapshots: only changed tools/flags are reported. */
    data class Diff(
        val changedTools: Map<String, Pair<String?, String?>>,
        val changedFlags: Map<String, Pair<Boolean?, Boolean?>>,
        val targetChanged: Boolean,
    ) {
        val isEmpty: Boolean = changedTools.isEmpty() && changedFlags.isEmpty() && !targetChanged
    }

    private fun validVersion(value: String?): Boolean = value == null || versionPattern.matches(value)

    private fun sanitizeTools(row: JSONObject?): Map<String, String?>? = runCatching {
        requireNotNull(row) { "Missing tools" }
        require(row.keys().asSequence().toSet() == tools.toSet()) { "Tool set must be exactly $tools" }
        tools.associateWith { key ->
            val raw = row.opt(key)
            when (raw) {
                JSONObject.NULL -> null
                is String -> raw.takeIf { validVersion(it) } ?: error("Invalid version for $key")
                else -> error("Invalid version type for $key")
            }
        }
    }.getOrNull()

    private fun sanitizeEnvPresent(row: JSONObject?): Map<String, Boolean?>? = runCatching {
        requireNotNull(row) { "Missing env presence flags" }
        require(row.keys().asSequence().toSet() == envKeys.toSet()) { "Env key set must be exactly $envKeys" }
        envKeys.associateWith { key ->
            val raw = row.opt(key)
            when (raw) {
                JSONObject.NULL -> null
                is Boolean -> raw
                else -> error("Invalid presence flag for $key")
            }
        }
    }.getOrNull()

    private fun sanitizeLineage(value: Any?): String? =
        (value as? String)?.let { AgentTaskIdentity.validLineage(it) }

    private fun sanitizeTarget(value: Any?): String? =
        (value as? String)?.takeIf { targetPattern.matches(it) }

    private fun sanitizeEvidence(value: Any?): EvidenceTag? =
        (value as? String)?.let { name ->
            EvidenceTag.values().firstOrNull { tag -> tag.name == name }
        }

    /** Encodes a snapshot to a bounded JSON object. Fails closed on invalid input. */
    fun encode(snapshot: Snapshot): JSONObject? = runCatching {
        require(snapshot.lineage.isNotEmpty())
        require(AgentTaskIdentity.validLineage(snapshot.lineage) != null) { "Invalid lineage" }
        require(snapshot.tools.keys == tools.toSet()) { "Tool set must be exactly $tools" }
        require(snapshot.tools.values.all { validVersion(it) }) { "Invalid tool version" }
        require(snapshot.target == null || targetPattern.matches(snapshot.target)) { "Invalid target" }
        require(snapshot.envPresent.keys == envKeys.toSet()) { "Env key set must be exactly $envKeys" }
        val encoded = JSONObject().put("lineage", snapshot.lineage).apply {
            put("tools", JSONObject().apply {
                snapshot.tools.forEach { (tool, version) -> put(tool, version ?: JSONObject.NULL) }
            })
            snapshot.target?.let { put("target", it) }
            put("env", JSONObject().apply {
                snapshot.envPresent.forEach { (key, present) -> put(key, present ?: JSONObject.NULL) }
            })
            put("evidence", snapshot.evidence.name)
            put("runOutcome", snapshot.runOutcome.name)
        }
        require(encoded.toString().length <= maxSnapshotSize) { "Snapshot too large" }
        encoded
    }.getOrNull()

    /** Decodes a snapshot from a JSON object. Fails closed on malformed/unbounded input. */
    fun decode(row: JSONObject?): Snapshot? = runCatching {
        requireNotNull(row)
        require(row.toString().length <= maxSnapshotSize) { "Snapshot too large" }
        require(row.keys().asSequence().all { it in allowedJsonKeys }) { "Unbounded JSON key" }
        val lineage = sanitizeLineage(row.get("lineage")) ?: error("Invalid lineage")
        val tools = sanitizeTools(row.optJSONObject("tools")) ?: error("Invalid tools")
        val rawTarget = if (row.has("target")) row.get("target") else null
        val target = if (rawTarget == null || rawTarget === JSONObject.NULL) null
            else sanitizeTarget(rawTarget) ?: error("Invalid target")
        val envPresent = sanitizeEnvPresent(row.optJSONObject("env")) ?: error("Invalid env flags")
        val evidence = sanitizeEvidence(row.get("evidence")) ?: error("Invalid evidence tag")
        val runOutcome = if (row.has("runOutcome"))
            RunOutcome.values().firstOrNull { it.name == row.getString("runOutcome") } ?: error("Invalid run outcome")
        else RunOutcome.UNKNOWN
        Snapshot(lineage, tools, target, envPresent, evidence, runOutcome)
    }.getOrNull()

    /** Compares two snapshots, reporting only bounded changes. */
    fun compare(before: Snapshot, after: Snapshot): Diff? = runCatching {
        require(AgentTaskIdentity.validLineage(before.lineage) != null &&
            before.lineage == after.lineage) { "Snapshots must share a valid lineage" }
        require(encode(before) != null && encode(after) != null) { "Invalid snapshot" }
        val changedTools = mutableMapOf<String, Pair<String?, String?>>()
        tools.forEach { tool ->
            val a = before.tools[tool]
            val b = after.tools[tool]
            if (a != b) changedTools[tool] = a to b
        }
        val changedFlags = mutableMapOf<String, Pair<Boolean?, Boolean?>>()
        envKeys.forEach { key ->
            val a = before.envPresent[key]
            val b = after.envPresent[key]
            if (a != b) changedFlags[key] = a to b
        }
        val targetChanged = before.target != after.target
        Diff(changedTools, changedFlags, targetChanged)
    }.getOrNull()

    private val allowedJsonKeys: Set<String> =
        setOf("lineage", "tools", "target", "env", "evidence", "runOutcome")
}
