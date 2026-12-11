package org.wirca.arca.cause

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wirca.arca.MainDatabase
import org.wirca.arca.rcacase.RcaCaseRepository

class CorrectionCommentHydrationTest {

    @Test
    fun `loading a case hydrates corrections comments and correction likes`() {
        val db = MainDatabase()
        db.case(1L)
        db.root(1L, db.cause(10L, 1L, "Cause"))
        db.correction(20L, 10L, "Fix", "Description", status = StatusOfCorrection.IMPLEMENTED.value)
        db.jdbc.update("INSERT INTO correctioncomments (correctionId, userId, comment, tag) VALUES (20, 7, 'Good fix', 3)")
        db.jdbc.update("INSERT INTO correctionlikes (correctionId, userId) VALUES (20, 8)")

        val loaded = RcaCaseRepository(db.jdbc).getRcaCase("case-1")!!
        val correction = loaded.causes.single().corrections.single()

        assertEquals(StatusOfCorrection.IMPLEMENTED, correction.getStatus())
        assertEquals(listOf(8L), correction.likes)
        assertEquals("Good fix", correction.comments.single().comment)
        assertEquals(CommentType.POSITIVE, correction.comments.single().getType())
    }
}
