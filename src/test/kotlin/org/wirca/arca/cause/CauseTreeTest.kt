package org.wirca.arca.cause

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.wirca.arca.rcacase.RcaCase

class CauseTreeTest {

    @Test
    fun `adding a named cause creates a child relation and adds it to the case`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        rcaCase.problem = root
        rcaCase.causes.add(root)

        val child = root.addCause("Child", null)

        assertEquals(root, child.getParent())
        assertTrue(child.isChildOf(root))
        assertTrue(root.getCauses().contains(child))
        assertTrue(rcaCase.causes.contains(child))
        assertEquals(root, child.effectRelations.first().causeTo)
    }

    @Test
    fun `a cause can have multiple parents and unrelated relations are excluded from parent tree`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        val firstParent = Cause(id = 11L, name = "First", rcaCase = rcaCase)
        val secondParent = Cause(id = 12L, name = "Second", rcaCase = rcaCase)
        val child = Cause(id = 13L, name = "Child", rcaCase = rcaCase)
        rcaCase.problem = root
        rcaCase.causes.addAll(listOf(root, firstParent, secondParent, child))

        root.addCause(firstParent)
        firstParent.addCause(child)
        secondParent.addCause(child)
        child.addCause(root)

        assertEquals(setOf(firstParent, secondParent), child.getParents())
        assertTrue(child.isChildOf(firstParent))
        assertTrue(child.isChildOf(secondParent))
        assertTrue(child.getRelations().isEmpty())
        assertEquals(setOf(firstParent, secondParent, root), child.getAllRelatedCauses())
    }

    @Test
    fun `deleting a cause detaches incoming and outgoing relations`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        val child = Cause(id = 11L, name = "Child", rcaCase = rcaCase)
        val grandchild = Cause(id = 12L, name = "Grandchild", rcaCase = rcaCase)
        root.addCause(child)
        child.addCause(grandchild)

        child.deleteCause()

        assertTrue(root.causeRelations.isEmpty())
        assertTrue(grandchild.effectRelations.isEmpty())
        assertTrue(root.getCauses().isEmpty())
        assertNull(child.getParent())
    }

    @Test
    fun `the root cause has no parent and cannot be deleted through the case`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        rcaCase.problem = root
        rcaCase.causes.add(root)

        rcaCase.deleteCause(root)

        assertEquals(root, rcaCase.problem)
        assertTrue(rcaCase.causes.contains(root))
        assertNull(root.getParent())
    }

    @Test
    fun `status and likes retain legacy behavior`() {
        val cause = Cause()

        cause.setStatus(StatusOfCause.FIXED)
        cause.likes.add(42L)
        cause.likes.add(42L)
        cause.likes.remove(42L)

        assertEquals(StatusOfCause.FIXED, cause.getStatus())
        assertEquals(listOf(42L), cause.likes)
        assertFalse(cause.likes.isEmpty())
    }

    @Test
    fun `cause traversal is ordered by relation id rather than insertion order`() {
        val root = Cause(id = 1L, name = "Root")
        val first = Cause(id = 2L, name = "First")
        val second = Cause(id = 3L, name = "Second")
        val firstRelation = Relation(id = 10L, causeFrom = first, causeTo = root)
        val secondRelation = Relation(id = 5L, causeFrom = second, causeTo = root)
        root.causeRelations.add(firstRelation)
        root.causeRelations.add(secondRelation)
        first.effectRelations.add(firstRelation)
        second.effectRelations.add(secondRelation)

        assertEquals(listOf("Second", "First"), root.getCauses().map { it.name })
    }
}
