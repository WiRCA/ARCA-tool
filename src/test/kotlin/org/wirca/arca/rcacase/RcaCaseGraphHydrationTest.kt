package org.wirca.arca.rcacase

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wirca.arca.MainDatabase

class RcaCaseGraphHydrationTest {

    @Test
    fun `loading a case hydrates causes relations classifications and likes`() {
        val db = MainDatabase()
        db.case(1L)
        db.root(1L, db.cause(10L, 1L, "Root"))
        db.cause(11L, 1L, "Child")
        db.relation(child = 11L, parent = 10L)
        db.classification(100L, 1L, "What", 1)
        db.classification(101L, 1L, "Where", 2)
        db.classify(11L, db.pair(20L, parentId = 100L, childId = 101L))
        db.jdbc.update("INSERT INTO causelikes (causeId, userId) VALUES (11, 42)")

        val loaded = RcaCaseRepository(db.jdbc).getRcaCase("case-1")!!

        assertEquals(2, loaded.causes.size)
        val root = loaded.causes.single { it.id == 10L }
        val child = loaded.causes.single { it.id == 11L }
        assertEquals(root, loaded.problem)
        assertEquals(listOf(child), root.getCauses().toList())
        assertEquals(listOf(root), child.getParents()?.toList())
        assertEquals(listOf(42L), child.likes)
        assertEquals(listOf(20L), child.classifications.map { it.id })
        assertEquals(100L, child.classifications.single().parent.id)
    }
}
