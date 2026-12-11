package org.wirca.arca.classification

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.Correction
import org.wirca.arca.cause.Relation
import org.wirca.arca.rcacase.RcaCase

class ClassificationAnalysisTest {
    private var nextId = 100L

    private fun rcaCase(id: Long) = RcaCase(id = id).also { rcaCase ->
        rcaCase.problem = Cause(id = nextId++, name = "Problem $id", rcaCase = rcaCase).also(rcaCase.causes::add)
    }

    private fun RcaCase.classification(id: Long, name: String, dimension: Int) =
        Classification(id, name, "", name.take(1), this, 1L, classificationDimension = dimension)

    private fun RcaCase.cause(parent: Cause, vararg pairs: Pair<Classification, Classification>): Cause {
        val cause = Cause(id = nextId++, name = "Cause $nextId", rcaCase = this)
        pairs.forEach { (where, what) -> cause.classifications.add(ClassificationPair(nextId++, where, what)) }
        causes.add(cause)
        val relation = Relation(nextId++, causeFrom = cause, causeTo = parent)
        parent.causeRelations.add(relation)
        cause.effectRelations.add(relation)
        return cause
    }

    private fun Cause.correct() = corrections.add(Correction(id = nextId++, name = "Fix", description = "", cause = this))

    @Test
    fun `table has process areas as rows and shares of classified causes with totals`() {
        val rcaCase = rcaCase(1L)
        val testing = rcaCase.classification(1L, "Testing", 2)
        val coding = rcaCase.classification(2L, "Coding", 2)
        val tools = rcaCase.classification(3L, "Tools", 1)
        val people = rcaCase.classification(4L, "People", 1)
        rcaCase.cause(rcaCase.problem!!, testing to tools).likes.add(1L)
        rcaCase.cause(rcaCase.problem!!, testing to tools).correct()
        rcaCase.cause(rcaCase.problem!!, testing to people)
        rcaCase.cause(rcaCase.problem!!, coding to people)

        val table = ClassificationTableData.fromCase(rcaCase, "Sum")

        assertEquals(listOf("Testing", "Coding", "Sum"), table.rowNames)
        assertEquals(listOf("Tools", "People", "Sum"), table.colNames)
        assertEquals(
            listOf(listOf(50.0, 25.0, 75.0), listOf(0.0, 25.0, 25.0), listOf(50.0, 50.0, 100.0)),
            table.table.map { row -> row.map { it.percentOfCauses } },
        )
        assertEquals(ClassificationTableData.Cell(50.0, 25.0, 25.0), table.table[0][0])
        assertEquals(ClassificationTableData.Cell(100.0, 25.0, 25.0), table.table[2][2])
    }

    @Test
    fun `table of unclassified causes has only empty totals`() {
        val table = ClassificationTableData.fromCase(rcaCase(1L))

        assertEquals(listOf(listOf(ClassificationTableData.Cell())), table.table)
    }

    @Test
    fun `diagram relates process areas and pairs once and connects them to the root`() {
        val rcaCase = rcaCase(1L)
        val testing = rcaCase.classification(1L, "Testing", 2)
        val coding = rcaCase.classification(2L, "Coding", 2)
        val tools = rcaCase.classification(3L, "Tools", 1)
        val people = rcaCase.classification(4L, "People", 1)
        val first = rcaCase.cause(rcaCase.problem!!, coding to people).apply { likes.add(1L) }
        val second = rcaCase.cause(first, testing to tools).apply { correct() }
        rcaCase.cause(second, coding to people)

        val diagram = ClassificationRelationMapData.fromCase(rcaCase)

        val expected = ClassificationRelationMapData.RelationData(strength = 2, likes = 1, corrections = 2)
        assertEquals(mapOf(1L to mapOf(2L to expected)), diagram.map.simpleRelations)
        assertEquals(listOf(mapOf("1:3" to mapOf("2:4" to expected))), diagram.map.pairRelations)
        assertEquals(setOf(2L), diagram.map.rootRelations.keys)
        assertEquals(setOf(1L, 2L, 3L, 4L), diagram.classifications.keys)
        assertEquals(2, diagram.classifications.getValue(1L).relevance)
        assertEquals(
            setOf(first.id, rcaCase.problem!!.id) + rcaCase.causes.last().id,
            diagram.classifications.getValue(1L).causeNames.getValue(second.id!!).neighbourCauseIds.keys,
        )
    }

    @Test
    fun `several cases are merged by classification name and keep their own roots`() {
        val cases = listOf(1L, 2L).map { id ->
            rcaCase(id).apply {
                cause(problem!!, classification(id * 10, "Testing", 2) to classification(id * 10 + 1, "Tools", 1))
            }
        }

        val diagram = ClassificationRelationMapData.fromCases(cases)

        assertEquals(setOf(10L, 11L), diagram.classifications.keys)
        assertEquals(2, diagram.map.rootRelations.getValue(10L).strength)
        assertTrue(diagram.map.simpleRelations.isEmpty())
        assertEquals(listOf("Testing", "Total"), ClassificationTableData.fromCases(cases).rowNames)
    }
}
