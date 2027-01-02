package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskArtifactReadinessTest {

    @Test fun check_matchingFile_ready() {
        val receipt = TaskArtifactReadiness.Receipt(
            "prereq-001",
            "report.txt",
            1024L,
            "a".repeat(64),
            "session-001",
            10000L
        )
        val result = TaskArtifactReadiness.check(
            receipt,
            1024L,
            "a".repeat(64),
            11000L
        )
        assertTrue(result.ready)
        assertEquals("prereq-001", result.prerequisiteTaskId)
        assertTrue(result.reason.contains("verified"))
        assertNotNull(result.expiresAtMs)
        assertEquals(10300000L, result.expiresAtMs) // 10000 + 300000
    }

    @Test fun check_matchingUppercaseHash_ready() {
        val receipt = TaskArtifactReadiness.Receipt("prereq-001", "report.txt", 1L, "ab".repeat(32), null, 1_000L)
        val result = TaskArtifactReadiness.check(receipt, 1L, "AB".repeat(32), 1_001L)
        assertTrue(result.ready)
    }

    @Test fun check_expired_notReady() {
        val receipt = TaskArtifactReadiness.Receipt(
            "prereq-001",
            "report.txt",
            1024L,
            "a".repeat(64),
            null,
            10000L
        )
        // nowMs = 10300001 (1 ms after expiry)
        val result = TaskArtifactReadiness.check(
            receipt,
            1024L,
            "a".repeat(64),
            10300001L
        )
        assertFalse(result.ready)
        assertTrue(result.reason.contains("expired"))
    }

    @Test fun check_sizeMismatch_notReady() {
        val receipt = TaskArtifactReadiness.Receipt(
            "prereq-001",
            "report.txt",
            1024L,
            "a".repeat(64),
            null,
            10000L
        )
        val result = TaskArtifactReadiness.check(
            receipt,
            2048L, // different size
            "a".repeat(64),
            11000L
        )
        assertFalse(result.ready)
        assertTrue(result.reason.contains("size mismatch"))
    }

    @Test fun check_shaMismatch_notReady() {
        val receipt = TaskArtifactReadiness.Receipt(
            "prereq-001",
            "report.txt",
            1024L,
            "a".repeat(64),
            null,
            10000L
        )
        val result = TaskArtifactReadiness.check(
            receipt,
            1024L,
            "b".repeat(64), // different hash
            11000L
        )
        assertFalse(result.ready)
        assertTrue(result.reason.contains("SHA-256 mismatch"))
    }

    @Test fun check_invalidInputs_rejected() {
        try {
            TaskArtifactReadiness.Receipt("", "file.txt", 100L, "a".repeat(64), null, 1000L)
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("prerequisiteTaskId"))
        }

        try {
            TaskArtifactReadiness.check(
                TaskArtifactReadiness.Receipt("p", "f.txt", 100L, "a".repeat(64), null, 1000L),
                -1L, // invalid size
                "a".repeat(64),
                10000L
            )
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("selectedFileSize"))
        }
    }

    @Test fun check_futureReceiptTimestamp_failsClosed() {
        val receipt = TaskArtifactReadiness.Receipt(
            "prereq-001", "report.txt", 10L, "a".repeat(64), null, 20_000L
        )
        val result = TaskArtifactReadiness.check(receipt, 10L, "a".repeat(64), 19_999L)
        assertFalse(result.ready)
        assertTrue(result.reason.contains("future"))
        assertNull(result.expiresAtMs)
    }

    @Test fun receipt_invalidHashCharacters_rejected() {
        try {
            TaskArtifactReadiness.Receipt("prereq-001", "report.txt", 10L, "g".repeat(64), null, 1L)
            assertFalse(true)
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("hex"))
        }
    }

    @Test fun isExpired_futureTimestamp() {
        val result = TaskArtifactReadiness.ReadinessResult("p", true, "ok", 10000L)
        assertTrue(TaskArtifactReadiness.isExpired(result, 11000L))
    }

    @Test fun isExpired_notExpired() {
        val result = TaskArtifactReadiness.ReadinessResult("p", true, "ok", 10000L)
        assertFalse(TaskArtifactReadiness.isExpired(result, 9000L))
    }

    @Test fun isExpired_nullExpiry_isExpired() {
        val result = TaskArtifactReadiness.ReadinessResult("p", false, "no receipt", null)
        assertTrue(TaskArtifactReadiness.isExpired(result, 1000L))
    }
}
