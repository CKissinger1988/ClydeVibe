package dev.clydevibe.term

import org.junit.Assert.*
import org.junit.Test

class AgentTaskOwnershipTest {
    private val lineage = AgentTaskIdentity.create("first", 100)!!
    private fun assignment(id: String, state: AgentTaskState, available: Boolean = true, task: String = lineage) =
        AgentTaskOwnership.Assignment(id, task, state, available)

    @Test fun blocksSecondOwnerUntilFirstReleasesClaim() {
        val owner = assignment("first", AgentTaskState.IN_PROGRESS)
        val reviewer = assignment("second", AgentTaskState.NEEDS_REVIEW)
        assertEquals(setOf("first"), AgentTaskOwnership.owners(listOf(owner, reviewer), lineage))
        assertTrue(AgentTaskOwnership.canClaim(listOf(owner, reviewer), "first", lineage, true))
        assertFalse(AgentTaskOwnership.canClaim(listOf(owner, reviewer), "second", lineage, true))
        assertTrue(AgentTaskOwnership.canClaim(listOf(owner.copy(state = AgentTaskState.NEEDS_REVIEW), reviewer),
            "second", lineage, true))
    }

    @Test fun unavailableOrUnrelatedAssignmentsDoNotClaimTask() {
        val unavailable = assignment("first", AgentTaskState.IN_PROGRESS, false)
        val other = assignment("other", AgentTaskState.IN_PROGRESS, task = AgentTaskIdentity.create("other", 100)!!)
        assertTrue(AgentTaskOwnership.canClaim(listOf(unavailable, other), "second", lineage, true))
        assertFalse(AgentTaskOwnership.canClaim(emptyList(), "second", lineage, false))
        assertFalse(AgentTaskOwnership.canClaim(emptyList(), "second", "invalid", true))
        assertFalse(AgentTaskOwnership.canClaim(emptyList(), null, lineage, true))
    }

    @Test fun ambiguousLegacyOwnersRequireReleaseBeforeAnotherClaim() {
        val a = assignment("first", AgentTaskState.IN_PROGRESS)
        val b = assignment("second", AgentTaskState.IN_PROGRESS)
        assertEquals(setOf("first", "second"), AgentTaskOwnership.owners(listOf(a,b), lineage))
        assertFalse(AgentTaskOwnership.canClaim(listOf(a,b), "first", lineage, true))
        assertFalse(AgentTaskOwnership.canClaim(listOf(a,b), "second", lineage, true))
    }

    @Test fun failoverEvidenceBindsCurrentTrackedClaimAndCompetitors() {
        val assignments = listOf(assignment("first", AgentTaskState.IN_PROGRESS),
            assignment("second", AgentTaskState.IN_PROGRESS))
        val state = AgentTaskOwnership.failoverState("first", lineage, 100L, 200L, assignments, true)!!
        assertEquals("first", state.sourceProfileId)
        assertEquals(lineage, state.lineageId)
        assertEquals(100L, state.claimAtMs)
        assertTrue(state.hasCompetingClaims)
        assertTrue(state.ownerPausedFailover)
        assertFalse(OwnershipFailoverGuard.check(state).failoverAllowed)
    }

    @Test fun failoverEvidenceRejectsMissingFutureAndUntrackedClaims() {
        val owner = assignment("first", AgentTaskState.IN_PROGRESS)
        assertNull(AgentTaskOwnership.failoverState("first", lineage, null, 200L, listOf(owner), false))
        assertNull(AgentTaskOwnership.failoverState("first", lineage, 201L, 200L, listOf(owner), false))
        assertNull(AgentTaskOwnership.failoverState("first", lineage, 100L, 200L, emptyList(), false))
        assertNull(AgentTaskOwnership.failoverState("other", lineage, 100L, 200L, listOf(owner), false))
        assertNull(AgentTaskOwnership.failoverState("first", lineage, 100L, 200L, listOf(owner, owner), false))
    }

    @Test fun unavailableInProgressClaimRequiresReview() {
        val lineage = AgentTaskIdentity.create("first", 100L)!!
        val active = AgentTaskOwnership.Assignment("first", lineage, AgentTaskState.IN_PROGRESS, true)
        val unavailable = AgentTaskOwnership.Assignment("second", lineage, AgentTaskState.IN_PROGRESS, false)
        val evidence = AgentTaskOwnership.failoverState("first", lineage, 100L, 200L,
            listOf(active, unavailable), false)!!
        assertTrue(evidence.legacyConflictUnresolved)
        assertFalse(OwnershipFailoverGuard.check(evidence).failoverAllowed)
    }
}
