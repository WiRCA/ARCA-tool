package org.wirca.arca.cause

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.wirca.arca.rca.MainDatabase

class RelationRepositoryTest {
    private val db = MainDatabase()
    private val repository = RelationRepository(db.jdbc)

    @Test
    fun `create preserves legacy child to parent direction and delete detaches both sides`() {
        db.case(1L)
        val parent = Cause(id = db.cause(1010L, 1L, "Parent"), name = "Parent")
        val child = Cause(id = db.cause(1011L, 1L, "Child"), name = "Child")

        val relation = repository.create(child, parent)

        assertEquals(1011L, db.value("SELECT causeFrom FROM relation WHERE id = ?", Long::class.java, relation.id!!))
        assertEquals(1010L, db.value("SELECT causeTo FROM relation WHERE id = ?", Long::class.java, relation.id!!))
        assertTrue(relation in parent.causeRelations)
        assertTrue(relation in child.effectRelations)

        repository.delete(relation)

        assertEquals(0, db.count("relation"))
        assertTrue(parent.causeRelations.isEmpty())
        assertTrue(child.effectRelations.isEmpty())
    }

    @Test
    fun `legacy relation actions only create within-case non-self relations and delete in either direction`() {
        db.case(1L)
        db.case(2L)
        val (first, second) = listOf(1011L, 1012L).map { db.cause(it, 1L) }
        val otherCase = db.cause(1013L, 2L)

        assertEquals(1, repository.createByCauseIds(first, second))
        assertEquals(0, repository.createByCauseIds(first, first))
        assertEquals(0, repository.createByCauseIds(first, otherCase))
        assertEquals(first, db.value("SELECT causeFrom FROM relation", Long::class.java))
        assertEquals(second, db.value("SELECT causeTo FROM relation", Long::class.java))
        assertEquals(1, repository.deleteByCauseIds(second, first))
        assertEquals(0, repository.deleteByCauseIds(first, second))
    }
}
