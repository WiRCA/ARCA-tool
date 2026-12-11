package org.wirca.arca.classification

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test
import org.wirca.arca.MainDatabase
import org.wirca.arca.cause.Cause
import org.wirca.arca.rcacase.RcaCase

class ClassificationGraphTest {

    @Test
    fun `cause classification set uses the legacy join table and preserves pair membership`() {
        val db = MainDatabase()
        val pairRepository = ClassificationPairRepository(db.jdbc, ClassificationRepository(db.jdbc))
        db.case(1L)
        db.classification(1001L, 1L, "What parent", 1)
        db.classification(1002L, 1L, "What child", 1)
        db.classification(1003L, 1L, "Where child", 2)
        db.pair(1010L, 1001L, 1002L)
        db.pair(1011L, 1001L, 1003L)

        val first = pairRepository.createFromIds(1001L, 1002L)
        val second = pairRepository.createFromIds(1001L, 1003L)
        val cause = Cause(id = db.cause(1020L, 1L), name = "Cause")
        cause.replaceClassifications(linkedSetOf(first, second))

        assertEquals(linkedSetOf(first, second), cause.classifications)

        db.classify(cause.id!!, first.id!!)
        db.classify(cause.id!!, second.id!!)

        assertEquals(listOf(1010L, 1011L), pairRepository.findByCauseId(cause.id!!).map { it.id })
    }

    @Test
    fun `replace cause classifications validates case ownership before replacing membership`() {
        val db = MainDatabase()
        val pairRepository = ClassificationPairRepository(db.jdbc, ClassificationRepository(db.jdbc))
        db.case(1L)
        db.case(2L)
        db.classification(1001L, 1L, "Parent", 1)
        db.classification(1002L, 1L, "Child", 1)
        db.classification(1003L, 2L, "Other case", 2)
        val cause = db.cause(1020L, 1L)
        db.classify(cause, db.pair(1010L, 1001L, 1002L))

        assertTrue(pairRepository.replaceForCause(cause, listOf(1001L to 1002L, 1001L to 1002L)))
        assertEquals(listOf(1010L), pairRepository.findByCauseId(cause).map { it.id })
        assertThrows<IllegalArgumentException> {
            pairRepository.replaceForCause(cause, listOf(1001L to 1003L))
        }
        assertEquals(listOf(1010L), pairRepository.findByCauseId(cause).map { it.id })
        assertTrue(pairRepository.replaceForCause(cause, emptyList()))
        assertEquals(emptyList<Long>(), pairRepository.findByCauseId(cause).map { it.id })
        assertEquals(false, pairRepository.replaceForCause(999L, emptyList()))
    }

    @Test
    fun `RCA case finds causes whose classification pair has the requested parent`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val what = Classification(
            id = 10L,
            name = "What",
            explanation = "",
            abbreviation = "W",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 1,
        )
        val where = Classification(
            id = 11L,
            name = "Where",
            explanation = "",
            abbreviation = "WH",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 2,
        )
        val pair = ClassificationPair(id = 50L, parent = what, child = where)
        val matchingCause = Cause(id = 20L, name = "Matching", rcaCase = rcaCase)
        val otherCause = Cause(id = 21L, name = "Other", rcaCase = rcaCase)
        matchingCause.classifications.add(pair)
        rcaCase.causes.addAll(listOf(matchingCause, otherCause))

        val result = rcaCase.getCauseNamesForClassification(10L)

        assertEquals(listOf(matchingCause), result)
        assertTrue(otherCause !in result)
    }

    @Test
    fun `cause classifications have deterministic pair ordering`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val parent = Classification(
            id = 1L,
            name = "Parent",
            explanation = "",
            abbreviation = "P",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 1,
        )
        val child = Classification(
            id = 2L,
            name = "Child",
            explanation = "",
            abbreviation = "C",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 2,
        )
        val first = ClassificationPair(id = 10L, parent = parent, child = child)
        val second = ClassificationPair(id = 5L, parent = parent, child = child)
        val cause = Cause(id = 1L, name = "Cause")

        cause.replaceClassifications(linkedSetOf(first, second))

        assertEquals(listOf(5L, 10L), cause.orderedClassifications().map { it.id })
    }
}
