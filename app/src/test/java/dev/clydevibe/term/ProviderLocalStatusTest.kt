package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import org.junit.Assert.*
import org.junit.Test

class ProviderLocalStatusTest {
    private val output = """
        CV_PROVIDER_STATUS_1 aarch64
        opencode found - matching-elf
        codex found 1.2.3 launcher
        claude found 1.2.3-beta launcher
        grok missing - unknown
        freebuff found - mismatch
    """.trimIndent()

    @Test fun localMetadataIsParsedWithoutInventingVersionOrAvailability() {
        val result = ProviderLocalStatus.parse(output)!!
        assertEquals("aarch64", result.machine)
        assertNull(result.entries.first { it.kind == SessionKind.OPENCODE }.packageVersion)
        assertEquals("1.2.3", result.entries.first { it.kind == SessionKind.CODEX }.packageVersion)
        assertFalse(result.entries.first { it.kind == SessionKind.GROK }.found)
        assertEquals(ProviderLocalStatus.Architecture.MISMATCH, result.entries.first { it.kind == SessionKind.FREEBUFF }.architecture)
    }

    @Test fun refusesMalformedDuplicateOrIncompleteEvidence() {
        assertNull(ProviderLocalStatus.parse(output + "\nfreebuff found - unknown"))
        assertNull(ProviderLocalStatus.parse(output.replace("grok missing - unknown\n", "")))
        assertNull(ProviderLocalStatus.parse(output.replace("grok missing - unknown", "grok missing 1.0.0 launcher")))
        assertNull(ProviderLocalStatus.parse(output.replace("1.2.3 launcher", "secret launcher")))
    }

    @Test fun classifiesBoundedLocalCheckFailuresWithoutExposingRawDetails() {
        val expected = mapOf(
            Triple(null, "private path or stderr", false) to ProviderLocalStatus.UnavailableReason.RUNNER_ERROR,
            Triple(null, null, false) to ProviderLocalStatus.UnavailableReason.MISSING_EXIT_STATUS,
            Triple(2, null, false) to ProviderLocalStatus.UnavailableReason.NONZERO_EXIT,
            Triple(0, null, true) to ProviderLocalStatus.UnavailableReason.OUTPUT_TOO_LARGE,
            Triple(0, null, false) to null,
        )
        expected.forEach { (metadata, reason) ->
            val result = ProviderLocalStatus.inspect(
                if (metadata.first == 0 && !metadata.third) output else "invalid",
                metadata.first,
                metadata.second,
                metadata.third,
            )
            if (reason == null) {
                assertTrue(result is ProviderLocalStatus.CheckResult.Available)
            } else {
                assertEquals(reason, (result as ProviderLocalStatus.CheckResult.Unavailable).reason)
                assertFalse(reason.message.contains("private path"))
            }
        }
        val malformed = ProviderLocalStatus.inspect("private path and arbitrary output", 0, null, false)
        assertEquals(
            ProviderLocalStatus.UnavailableReason.INVALID_RESPONSE,
            (malformed as ProviderLocalStatus.CheckResult.Unavailable).reason,
        )
    }
}
