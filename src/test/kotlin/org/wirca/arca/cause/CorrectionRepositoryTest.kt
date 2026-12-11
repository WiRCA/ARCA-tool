package org.wirca.arca.cause

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.wirca.arca.rca.MainDatabase

class CorrectionRepositoryTest {
    private val db = MainDatabase()
    private val repository = CorrectionRepository(db.jdbc)
    private val case = db.case(3L, ownerId = 10L)
    private val cause = db.cause(1004L, case)
    private val correction = db.correction(1005L, cause, "Fix", "Description")

    @Test
    fun `correction creation supplies the required legacy fields`() {
        val id = repository.createForCause(cause, "New fix", "Detailed corrective action")

        assertNotNull(id)
        assertEquals(cause, db.value("SELECT causeId FROM correction WHERE id = ?", Long::class.java, id!!))
        assertEquals("New fix", db.value("SELECT name FROM correction WHERE id = ?", String::class.java, id))
        assertEquals("Detailed corrective action", db.value("SELECT description FROM correction WHERE id = ?", String::class.java, id))
        assertEquals(1, db.value("SELECT statusValue FROM correction WHERE id = ?", Int::class.java, id))
        assertEquals(null, repository.createForCause(999L, "Missing", "No cause exists"))
    }

    @Test
    fun `corrections for a cause include like state in id order`() {
        val another = db.correction(1007L, cause, "Another fix", "Second action")
        db.jdbc.update(
            "INSERT INTO correctionlikes (correctionId, userId) VALUES (?, 11), (?, 11), (?, 12)",
            correction, correction, another,
        )

        assertEquals(
            listOf(
                CorrectionSummary(correction, "Fix", "Description", 2, true),
                CorrectionSummary(another, "Another fix", "Second action", 1, false),
            ),
            repository.findByCauseId(cause, 11L),
        )
        assertEquals(emptyList<CorrectionSummary>(), repository.findByCauseId(999L, null))
    }

    @Test
    fun `likes are persisted once and state matches legacy response`() {
        assertEquals(CorrectionAccess(case, 10L, false), repository.findAccess(correction))
        assertEquals(1, repository.addLike(correction, 11L))
        assertEquals(0, repository.addLike(correction, 11L))
        assertEquals(CorrectionLikeState(1, true, false), repository.findLikeState(correction, 11L, 10L))
        assertEquals(1, repository.addLike(correction, 10L, allowDuplicate = true))
        assertEquals(1, repository.addLike(correction, 10L, allowDuplicate = true))
        assertEquals(CorrectionLikeState(3, true, true), repository.findLikeState(correction, 10L, 10L))
        assertEquals(1, repository.removeLike(correction, 11L))
        assertEquals(0, repository.removeLike(correction, 11L))
        assertEquals(1, repository.removeLike(correction, 10L))
        assertEquals(CorrectionLikeState(1, true, true), repository.findLikeState(correction, 10L, 10L))
    }
}
