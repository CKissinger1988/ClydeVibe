package dev.clydevibe.term

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BuildEnvironmentSnapshotTest {

    private val validLineage = "profile:c34a1f36-832a-4f9e-8b3e-104f90c2710a:1700000000000"

    private fun fullTools() = BuildEnvironmentSnapshot.tools.associateWith { "1.0.0" }

    private fun fullEnv() = BuildEnvironmentSnapshot.envKeys.associateWith { it -> true }

    private fun snapshot(
        lineage: String = validLineage,
        tools: Map<String, String?> = fullTools(),
        target: String? = "api-34-arm64-v8a",
        envPresent: Map<String, Boolean?> = fullEnv(),
        evidence: BuildEnvironmentSnapshot.EvidenceTag = BuildEnvironmentSnapshot.EvidenceTag.UNKNOWN,
    ) = BuildEnvironmentSnapshot.Snapshot(lineage, tools, target, envPresent, evidence)

    @Test fun roundTripPreservesMetadataOnly() {
        val original = snapshot()
        val encoded = BuildEnvironmentSnapshot.encode(original)!!
        val decoded = BuildEnvironmentSnapshot.decode(encoded)!!
        assertEquals(original, decoded)
    }

    @Test fun missingOutcomeIsLegacyUnknownAndObservedOutcomeRoundTrips() {
        val legacy = BuildEnvironmentSnapshot.encode(snapshot())!!.apply { remove("runOutcome") }
        assertEquals(BuildEnvironmentSnapshot.RunOutcome.UNKNOWN,
            BuildEnvironmentSnapshot.decode(legacy)!!.runOutcome)
        for (outcome in BuildEnvironmentSnapshot.RunOutcome.values()) {
            val decoded = BuildEnvironmentSnapshot.decode(BuildEnvironmentSnapshot.encode(
                snapshot().copy(runOutcome = outcome))!!)!!
            assertEquals(outcome, decoded.runOutcome)
        }
        val invalid = BuildEnvironmentSnapshot.encode(snapshot())!!.put("runOutcome", "DEPLOYED")
        assertNull(BuildEnvironmentSnapshot.decode(invalid))
    }

    @Test fun roundTripWithNullVersionsAndAbsentFlags() {
        val original = snapshot(
            tools = BuildEnvironmentSnapshot.tools.associateWith { null },
            target = null,
            envPresent = BuildEnvironmentSnapshot.envKeys.associateWith { false },
        )
        val encoded = BuildEnvironmentSnapshot.encode(original)!!
        val decoded = BuildEnvironmentSnapshot.decode(encoded)!!
        assertEquals(original, decoded)
        // Null versions round-trip as null, never as a fabricated value.
        assertTrue(decoded.tools.values.all { it == null })
        assertTrue(decoded.envPresent.values.all { it == false })
    }

    @Test fun evidenceTagIsBoundedAndDefaultsToNoFabricatedResult() {
        assertEquals(4, BuildEnvironmentSnapshot.EvidenceTag.values().size)
        assertEquals(BuildEnvironmentSnapshot.EvidenceTag.UNKNOWN, snapshot().evidence)
        for (tag in BuildEnvironmentSnapshot.EvidenceTag.values()) {
            val encoded = BuildEnvironmentSnapshot.encode(snapshot(evidence = tag))!!
            assertEquals(tag.name, encoded.getString("evidence"))
            assertEquals(tag, BuildEnvironmentSnapshot.decode(encoded)!!.evidence)
        }
    }

    @Test fun rejectsUnknownToolName() {
        val badTools = fullTools().toMutableMap()
        badTools["mystery-tool"] = "1.0.0"
        badTools.remove("gradle")
        assertNull(BuildEnvironmentSnapshot.encode(snapshot(tools = badTools)))
    }

    @Test fun rejectsMissingAllowlistedTool() {
        val badTools = fullTools().toMutableMap()
        badTools.remove("adb")
        assertNull(BuildEnvironmentSnapshot.encode(snapshot(tools = badTools)))
    }

    @Test fun rejectsInvalidVersionStrings() {
        for (bad in listOf("1.0.0-beta", "v1.0", "1.0.0.0.0.0", "1..0", "", "not-a-version")) {
            assertNull(BuildEnvironmentSnapshot.encode(snapshot(
                tools = BuildEnvironmentSnapshot.tools.associateWith { bad },
            )))
        }
    }

    @Test fun acceptsSanitizedVersionsAndRejectsOutOfBounds() {
        for (good in listOf("1", "1.0", "1.0.0", "34.2.15", "0.0.0")) {
            assertNotNull(BuildEnvironmentSnapshot.encode(snapshot(
                tools = BuildEnvironmentSnapshot.tools.associateWith { good },
            )))
        }
        assertNull(BuildEnvironmentSnapshot.encode(snapshot(
            tools = BuildEnvironmentSnapshot.tools.associateWith { "1.2.3.4.5.6" },
        )))
    }

    @Test fun rejectsInvalidBuildTarget() {
        for (bad in listOf("api 34", "api;34", "api<34>", "a".repeat(81))) {
            assertNull(BuildEnvironmentSnapshot.encode(snapshot(target = bad)))
        }
        assertNotNull(BuildEnvironmentSnapshot.encode(snapshot(target = "api-34_arm64.v8a/x")))
        assertNotNull(BuildEnvironmentSnapshot.encode(snapshot(target = null)))
    }

    @Test fun rejectsUnknownEnvKeyAndNonBooleanFlags() {
        val badEnv = fullEnv().toMutableMap()
        badEnv["SECRET_KEY"] = true
        badEnv.remove("JAVA_HOME")
        assertNull(BuildEnvironmentSnapshot.encode(snapshot(envPresent = badEnv)))

        val encoded = BuildEnvironmentSnapshot.encode(snapshot())!!
        encoded.getJSONObject("env").put("JAVA_HOME", "/usr/lib/java")
        assertNull(BuildEnvironmentSnapshot.decode(encoded))
    }

    @Test fun rejectsInvalidLineage() {
        for (bad in listOf(null, "", "profile:source:-1", "profile:source:01", "other", "not-lineage")) {
            if (bad != null) assertNull(BuildEnvironmentSnapshot.encode(snapshot(lineage = bad)))
            val row = BuildEnvironmentSnapshot.encode(snapshot())!!
            row.put("lineage", bad ?: JSONObject.NULL)
            assertNull(BuildEnvironmentSnapshot.decode(row))
        }
    }

    @Test fun rejectsMalformedAndUnboundedJson() {
        val validEncoded = BuildEnvironmentSnapshot.encode(snapshot())!!
        // Extra unbounded key.
        val unbounded = JSONObject(validEncoded.toString()).put("extra", "nope")
        assertNull(BuildEnvironmentSnapshot.decode(unbounded))
        // Wrong types.
        val wrongType = JSONObject(validEncoded.toString()).put("lineage", 123)
        assertNull(BuildEnvironmentSnapshot.decode(wrongType))
        val wrongEnv = JSONObject(validEncoded.toString()).getJSONObject("env")
            .put("JAVA_HOME", "yes") // string instead of boolean
        assertNull(BuildEnvironmentSnapshot.decode(JSONObject(validEncoded.toString()).put("env", wrongEnv)))
        for (badTarget in listOf("invalid target", 34, JSONObject.NULL)) {
            val row = JSONObject(validEncoded.toString()).put("target", badTarget)
            if (badTarget === JSONObject.NULL) assertNull(BuildEnvironmentSnapshot.decode(row)?.target)
            else assertNull(BuildEnvironmentSnapshot.decode(row))
        }
        val nullFlag = JSONObject(validEncoded.toString())
        nullFlag.getJSONObject("env").put("JAVA_HOME", JSONObject.NULL)
        assertNull(BuildEnvironmentSnapshot.decode(nullFlag)!!.envPresent["JAVA_HOME"])
        // Null input.
        assertNull(BuildEnvironmentSnapshot.decode(null))
        // Empty object.
        assertNull(BuildEnvironmentSnapshot.decode(JSONObject()))
    }

    @Test fun noSecretValueOrPathLeakageInEncodedSnapshot() {
        val snapshotJson = BuildEnvironmentSnapshot.encode(snapshot())!!
        val encoded = snapshotJson.toString().lowercase()
        // No env values or paths.
        assertFalse(encoded.contains("/usr"))
        assertFalse(encoded.contains("/opt"))
        assertFalse(encoded.contains("home/"))
        assertFalse(encoded.contains("java_home="))
        assertFalse(encoded.contains("android_home="))
        assertFalse(encoded.contains("sdk_root="))
        // No credentials or command output.
        assertFalse(encoded.contains("password"))
        assertFalse(encoded.contains("token"))
        assertFalse(encoded.contains("credential"))
        assertFalse(encoded.contains("secret"))
        assertFalse(encoded.contains("stdout"))
        assertFalse(encoded.contains("stderr"))
        // Only bounded keys appear.
        val keys = snapshotJson.keys().asSequence().toSet()
        assertEquals(setOf("lineage", "tools", "target", "env", "evidence", "runOutcome"), keys)
    }

    @Test fun snapshotDiffReportsOnlyChanges() {
        val before = snapshot(
            tools = mapOf("java" to "17.0.0", "gradle" to "8.0", "node" to null, "python3" to null, "git" to null, "adb" to null),
            target = "api-33-arm64-v8a",
            envPresent = mapOf("JAVA_HOME" to true, "ANDROID_HOME" to false, "ANDROID_SDK_ROOT" to false),
        )
        val after = snapshot(
            tools = mapOf("java" to "17.0.1", "gradle" to "8.0", "node" to "20.0.0", "python3" to null, "git" to null, "adb" to null),
            target = "api-34-arm64-v8a",
            envPresent = mapOf("JAVA_HOME" to true, "ANDROID_HOME" to true, "ANDROID_SDK_ROOT" to false),
        )
        val diff = BuildEnvironmentSnapshot.compare(before, after)!!
        assertEquals(validLineage, before.lineage)
        assertEquals(validLineage, after.lineage)
        assertEquals("17.0.0", diff.changedTools["java"]!!.first)
        assertEquals("17.0.1", diff.changedTools["java"]!!.second)
        assertEquals("20.0.0", diff.changedTools["node"]!!.second)
        assertTrue(diff.changedTools["gradle"] == null) // unchanged
        assertTrue(diff.changedFlags["ANDROID_HOME"] == Pair(false, true))
        assertTrue(diff.changedFlags["JAVA_HOME"] == null) // unchanged
        assertTrue(diff.targetChanged)
        assertFalse(diff.isEmpty)
    }

    @Test fun snapshotDiffIdenticalSnapshotsIsEmpty() {
        val original = snapshot()
        val diff = BuildEnvironmentSnapshot.compare(original, original)!!
        assertTrue(diff.isEmpty)
        assertTrue(diff.changedTools.isEmpty())
        assertTrue(diff.changedFlags.isEmpty())
        assertFalse(diff.targetChanged)
    }

    @Test fun compareRequiresSameLineage() {
        val a = snapshot(lineage = "profile:source:100")
        val b = snapshot(lineage = "profile:source:200")
        assertNull(BuildEnvironmentSnapshot.compare(a, b))
    }

    @Test fun evidenceLinkageDoesNotFabricateLiveResults() {
        // Only owner-supplied evidence tags are accepted; nothing synthesizes CI_PASSED/CI_FAILED.
        for (tag in listOf(
            BuildEnvironmentSnapshot.EvidenceTag.CI_PASSED,
            BuildEnvironmentSnapshot.EvidenceTag.CI_FAILED,
            BuildEnvironmentSnapshot.EvidenceTag.OWNER_REVIEWED,
        )) {
            val encoded = BuildEnvironmentSnapshot.encode(snapshot(evidence = tag))!!
            assertEquals(tag, BuildEnvironmentSnapshot.decode(encoded)!!.evidence)
        }
        // Unknown/garbage evidence tags fail closed.
        val bogus = JSONObject(BuildEnvironmentSnapshot.encode(snapshot())!!.toString())
            .put("evidence", "PRODUCTION_DEPLOYMENT")
        assertNull(BuildEnvironmentSnapshot.decode(bogus))
    }
    @Test fun unknownPresenceIsDistinctFromAbsent() {
        val unknown = snapshot(envPresent = BuildEnvironmentSnapshot.envKeys.associateWith { null as Boolean? })
        val absent = snapshot(envPresent = BuildEnvironmentSnapshot.envKeys.associateWith { false })
        assertEquals(unknown, BuildEnvironmentSnapshot.decode(BuildEnvironmentSnapshot.encode(unknown)))
        val diff = BuildEnvironmentSnapshot.compare(unknown, absent)!!
        assertEquals(null to false, diff.changedFlags["JAVA_HOME"])
        val invalid = unknown.copy(tools = emptyMap())
        assertNull(BuildEnvironmentSnapshot.compare(invalid, unknown))
    }

}
