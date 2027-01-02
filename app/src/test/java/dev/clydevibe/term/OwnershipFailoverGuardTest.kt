package dev.clydevibe.term

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnershipFailoverGuardTest {

    @Test fun check_noOwnerClaim_blocked() {
        val state = OwnershipFailoverGuard.OwnershipState(
            lineageId = "lineage-1",
            ownerClaimed = false,
            claimAtMs = null,
            hasCompetingClaims = false,
            ownerPausedFailover = false,
            legacyConflictUnresolved = false,
            sourceProfileId = "source-1",
        )
        val result = OwnershipFailoverGuard.check(state)
        assertFalse(result.failoverAllowed)
        assertTrue(result.requiresOwnerReview)
        assertTrue(result.reason.contains("No active owner claim"))
    }

    @Test fun check_competingClaims_blocked() {
        val state = OwnershipFailoverGuard.OwnershipState(
            lineageId = "lineage-1",
            ownerClaimed = true,
            claimAtMs = 1000L,
            hasCompetingClaims = true,
            ownerPausedFailover = false,
            legacyConflictUnresolved = false,
            sourceProfileId = "source-1",
        )
        val result = OwnershipFailoverGuard.check(state)
        assertFalse(result.failoverAllowed)
        assertTrue(result.reason.contains("Competing owner claims"))
    }

    @Test fun check_ownerPaused_blocked() {
        val state = OwnershipFailoverGuard.OwnershipState(
            lineageId = "lineage-1",
            ownerClaimed = true,
            claimAtMs = 1000L,
            hasCompetingClaims = false,
            ownerPausedFailover = true,
            legacyConflictUnresolved = false,
            sourceProfileId = "source-1",
        )
        val result = OwnershipFailoverGuard.check(state)
        assertFalse(result.failoverAllowed)
        assertTrue(result.reason.contains("paused automatic failover"))
    }

    @Test fun check_legacyConflictUnresolved_blocked() {
        val state = OwnershipFailoverGuard.OwnershipState(
            lineageId = "lineage-1",
            ownerClaimed = true,
            claimAtMs = 1000L,
            hasCompetingClaims = false,
            ownerPausedFailover = false,
            legacyConflictUnresolved = true,
            sourceProfileId = "source-1",
        )
        val result = OwnershipFailoverGuard.check(state)
        assertFalse(result.failoverAllowed)
        assertTrue(result.reason.contains("Unresolved legacy conflict"))
    }

    @Test fun check_allGuardsPassed_allowed() {
        val state = OwnershipFailoverGuard.OwnershipState(
            lineageId = "lineage-1",
            ownerClaimed = true,
            claimAtMs = 1000L,
            hasCompetingClaims = false,
            ownerPausedFailover = false,
            legacyConflictUnresolved = false,
            sourceProfileId = "source-1",
        )
        val result = OwnershipFailoverGuard.check(state)
        assertTrue(result.failoverAllowed)
        assertFalse(result.requiresOwnerReview)
        assertTrue(result.reason.contains("Ownership guard passed"))
    }

    @Test fun check_invalidLineageId_rejected() {
        try {
            OwnershipFailoverGuard.OwnershipState(
                lineageId = "",
                ownerClaimed = true,
                claimAtMs = 1000L,
                hasCompetingClaims = false,
                ownerPausedFailover = false,
                legacyConflictUnresolved = false,
            )
            assertFalse(true) // should have thrown
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("lineageId"))
        }
    }

    @Test fun isValidLineageId_valid() {
        assertTrue(OwnershipFailoverGuard.isValidLineageId("lineage-1"))
        assertTrue(OwnershipFailoverGuard.isValidLineageId("abc_123:def"))
    }

    @Test fun isValidLineageId_invalid() {
        assertFalse(OwnershipFailoverGuard.isValidLineageId(""))
        assertFalse(OwnershipFailoverGuard.isValidLineageId("a".repeat(129)))
        assertFalse(OwnershipFailoverGuard.isValidLineageId("lineage with spaces"))
    }
    @Test fun missingClaimTimeCannotAuthorizeFailover() {
        val state = OwnershipFailoverGuard.OwnershipState("lineage", true, null, false, false, false, "source-1")
        assertFalse(OwnershipFailoverGuard.check(state).failoverAllowed)
        assertFalse(OwnershipFailoverGuard.check(state.copy(claimAtMs = 0L)).failoverAllowed)
    }
}
