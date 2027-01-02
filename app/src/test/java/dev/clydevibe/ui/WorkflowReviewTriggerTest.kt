package dev.clydevibe.ui

import org.junit.Assert.*
import org.junit.Test

class WorkflowReviewTriggerTest {
    @Test fun scheduleIsBoundedOneShotAndOnlyDueAtOrAfterTime() {
        val trigger = WorkflowReviewTrigger.schedule(100, 1)!!
        assertFalse(trigger.isDue(60099))
        assertTrue(trigger.isDue(60100))
        assertTrue(trigger.isDue(60101))
        assertNull(trigger.acknowledge())
        assertNull(WorkflowReviewTrigger.schedule(100, 0))
        assertNull(WorkflowReviewTrigger.schedule(100, 10081))
        assertNull(WorkflowReviewTrigger.schedule(Long.MAX_VALUE, 1))
        assertNull(WorkflowReviewTrigger.restore("SCHEDULED", null))
        assertNull(WorkflowReviewTrigger.restore("UNKNOWN", 100))
        assertEquals(trigger, WorkflowReviewTrigger.restore("SCHEDULED", 60100))
        assertEquals(trigger, trigger.afterTask("build", 0, null, true, 200))
    }

    @Test fun eventsOnlyUseDefinitiveStandaloneResultsAndCoalesce() {
        val build = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.BUILD_SUCCESS)
        assertEquals(build, build.afterTask("test", 0, null, true, 100))
        assertEquals(build, build.afterTask("build", 0, null, false, 100))
        assertEquals(build, build.afterTask("build", null, null, true, 100))
        assertEquals(build, build.afterTask("build", -1, null, true, 100))
        assertEquals(build, WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.BUILD_FAILURE)
            .afterTask("build", -1, null, true, 100))
        assertEquals(build, build.afterTask("build", 0, "Cancelled", true, 100))
        val pending = build.afterTask("build", 0, null, true, 100)
        assertTrue(pending.isDue(100))
        assertEquals(pending, pending.afterTask("build", 0, null, true, 200))
        assertEquals(build, pending.acknowledge())
        val buildFailed = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.BUILD_FAILURE)
        assertEquals(buildFailed, buildFailed.afterTask("build", 0, null, true, 100))
        assertTrue(buildFailed.afterTask("build", 1, null, true, 100).isDue(100))
        assertEquals(buildFailed, buildFailed.afterTask("test", 1, null, true, 100))
        assertEquals(buildFailed, buildFailed.afterTask("build", 1, null, true, 100).acknowledge())
        val testOk = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.TEST_SUCCESS)
        assertEquals(testOk, testOk.afterTask("build", 0, null, true, 100))
        assertFalse(testOk.afterTask("test", 1, null, true, 100).isDue(100))
        assertTrue(testOk.afterTask("test", 0, null, true, 100).isDue(100))
        assertEquals(testOk, testOk.afterTask("test", 0, null, true, 100).acknowledge())
        assertEquals(testOk, WorkflowReviewTrigger.restore("TEST_SUCCESS", null))
        assertEquals(buildFailed, WorkflowReviewTrigger.restore("BUILD_FAILURE", null))
        assertEquals(buildFailed, buildFailed.afterTask("build", 1, null, false, 100))
        assertEquals(buildFailed, buildFailed.afterTask("build", 1, "Cancelled", true, 100))
        assertEquals(testOk, testOk.afterTask("test", 0, null, false, 100))
        assertEquals(testOk, testOk.afterTask("test", 0, "Cancelled", true, 100))
        val failed = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.TEST_FAILURE)
        assertFalse(failed.afterTask("test", 0, null, true, 100).isDue(100))
        assertTrue(failed.afterTask("test", 1, null, true, 100).isDue(100))
        assertEquals(failed, failed.afterTask("build", 1, null, true, 100))
        val any = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.TASK_FAILURE)
        assertTrue(any.afterTask("bundle", 2, null, true, 100).isDue(100))
        assertFalse(any.afterTask("other", 1, null, true, 100).isDue(100))
        val anySuccess = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.TASK_SUCCESS)
        assertTrue(anySuccess.afterTask("bundle", 0, null, true, 100).isDue(100))
        assertTrue(anySuccess.afterTask("build", 0, null, true, 100).isDue(100))
        assertFalse(anySuccess.afterTask("test", 1, null, true, 100).isDue(100))
        assertFalse(anySuccess.afterTask("other", 0, null, true, 100).isDue(100))
        assertEquals(anySuccess, anySuccess.afterTask("bundle", 0, null, false, 100))
        assertEquals(anySuccess, anySuccess.afterTask("bundle", 0, "Cancelled", true, 100))
        assertEquals(anySuccess, WorkflowReviewTrigger.restore("TASK_SUCCESS", null))
        assertEquals(anySuccess, anySuccess.afterTask("bundle", 0, null, true, 100).acknowledge())
    }

    @Test fun instrumentationEventsRequireDefinitivePinnedHelperSummary() {
        fun summary(outcome: String, count: Int, target: String = "CONFIRMED") =
            "Instrumentation outcome: $outcome\nInstrumentation reported tests: $count\n" +
                "Instrumentation target check: $target\nInstrumentation report: /project/test_instrument.txt\n" +
                "Instrumentation report SHA-256: ${"a".repeat(64)}\n"
        assertEquals(0, WorkflowReviewTrigger.instrumentationEvent(summary("PASSED", 2), 0, null))
        assertEquals(1, WorkflowReviewTrigger.instrumentationEvent(summary("FAILED", 0), 1, null))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("UNCONFIRMED", 0), 1, null))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("PASSED", 2, "UNAVAILABLE"), 0, null))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("PASSED", 0), 0, null))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("FAILED", 0), 0, null))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("PASSED", 2), null, null))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("PASSED", 2), 0, "connection lost"))
        assertNull(WorkflowReviewTrigger.instrumentationEvent(summary("PASSED", 2) + "extra\n", 0, null))
        val pass = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.INSTRUMENTATION_SUCCESS)
        assertEquals(10L, pass.afterTask("instrumentation", 0, null, true, 10).dueAt)
        assertNull(pass.afterTask("test", 0, null, true, 10).dueAt)
        assertNull(pass.afterTask("instrumentation", 0, null, false, 10).dueAt)
        val fail = WorkflowReviewTrigger.Trigger(WorkflowReviewTrigger.Kind.INSTRUMENTATION_FAILURE)
        assertEquals(10L, fail.afterTask("instrumentation", 1, null, true, 10).dueAt)
        assertNull(fail.afterTask("instrumentation", 124, null, true, 10).dueAt)
    }
}
