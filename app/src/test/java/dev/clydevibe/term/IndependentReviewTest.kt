package dev.clydevibe.term

import dev.clydevibe.env.SessionKind
import org.junit.Assert.*
import org.junit.Test

class IndependentReviewTest {
    @Test fun requiresDistinctProvidersAndBoundEvidence() {
        val record = IndependentReview.Record(SessionKind.CODEX, SessionKind.CLAUDE, "a".repeat(64),
            IndependentReview.Verdict.CONCERNS, "Check boundary", "Author missed boundary", 200)
        assertTrue(IndependentReview.valid(record))
        assertEquals(record, IndependentReview.decode(IndependentReview.encode(record)))
        assertFalse(IndependentReview.valid(record.copy(reviewer = SessionKind.CODEX)))
        val task = TaskInbox.create("Review change", TaskInbox.Priority.NORMAL, 100)!!
        assertNull(TaskInbox.addIndependentReview(task, record))
    }
    @Test fun removalRequiresExactRecord() {
        val task = TaskInbox.create("Review change", TaskInbox.Priority.NORMAL, 100)!!
        val criterion = TaskInbox.addCriterion(task, "Check result", 101)!!
        val evidence = TaskAcceptance.Evidence("b".repeat(64), "00000000-0000-0000-0000-000000000001",
            "test", 102, 10, "success", 0, "a".repeat(64))
        val linked = TaskInbox.linkEvidence(criterion, criterion.criteria.single().id, evidence, 103)!!
        val record = IndependentReview.Record(SessionKind.CODEX, SessionKind.CLAUDE, evidence.digest,
            IndependentReview.Verdict.AGREES, "Checked result", "Matches summary", 104)
        val reviewed = TaskInbox.addIndependentReview(linked, record)!!
        assertNull(TaskInbox.removeIndependentReview(reviewed, record.copy(at = 105), 106))
        val removed = TaskInbox.removeIndependentReview(reviewed, record, 106)!!
        assertTrue(removed.independentReviews.isEmpty())
        assertEquals(linked.criteria, removed.criteria)
    }
    @Test fun artifactReviewIsBoundAndRemovedWithReceipt() {
        val task = TaskInbox.create("Review patch", TaskInbox.Priority.NORMAL, 100)!!
        val receipt = TaskArtifactReceipt.Receipt(TaskArtifactReceipt.Kind.PATCH, "session 1", "a".repeat(64), 12, 101)
        val linked = TaskInbox.addArtifact(task, receipt)!!
        val review = IndependentReview.Record(SessionKind.CODEX, SessionKind.CLAUDE, receipt.digest,
            IndependentReview.Verdict.AGREES, "Checked patch", "Matches summary", 102)
        val reviewed = TaskInbox.addIndependentReview(linked, review)!!
        assertEquals(reviewed, TaskInbox.decode(TaskInbox.encode(listOf(reviewed)))!!.single())
        val removed = TaskInbox.removeArtifact(reviewed, receipt, 103)!!
        assertTrue(removed.independentReviews.isEmpty())
        assertNull(TaskInbox.addIndependentReview(task, review))
    }
    @Test fun rejectsInvalidReviewProvenanceFields() {
        val record = IndependentReview.Record(SessionKind.CODEX, SessionKind.CLAUDE, "a".repeat(64),
            IndependentReview.Verdict.INCONCLUSIVE, "No verified evidence", "Owner review only", 200)
        assertTrue(IndependentReview.valid(record))
        assertFalse(IndependentReview.valid(record.copy(reviewer = SessionKind.SHELL)))
        assertFalse(IndependentReview.valid(record.copy(fingerprint = "g".repeat(64))))
        assertFalse(IndependentReview.valid(record.copy(at = 0)))
        assertFalse(IndependentReview.valid(record.copy(findings = "")))
    }
}
