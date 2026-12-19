package org.wirca.arca.rcacase

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.Correction
import org.wirca.arca.cause.Relation
import org.wirca.arca.classification.Classification
import org.wirca.arca.classification.ClassificationPair
import tools.jackson.databind.ObjectMapper

class RcaCaseGraphBootstrapServiceTest {
    private val service = RcaCaseGraphBootstrapService()

    @Test
    fun `builds root child and non-hierarchical adjacency data in deterministic order`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case", ownerId = 7L)
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        val child = Cause(id = 11L, name = "Child", rcaCase = rcaCase)
        val related = Cause(id = 12L, name = "Related", rcaCase = rcaCase)
        rcaCase.problem = root
        rcaCase.causes.addAll(listOf(related, child, root))

        val childToRoot = Relation(id = 1L, causeFrom = child, causeTo = root)
        val relation = Relation(id = 2L, causeFrom = root, causeTo = related)
        root.causeRelations.add(childToRoot)
        child.effectRelations.add(childToRoot)
        root.effectRelations.add(relation)
        related.causeRelations.add(relation)

        val graph = service.build(rcaCase, currentUserId = null, initialEventCursor = 23L)

        assertEquals(listOf("10", "11", "12"), graph.graphJson.map { it.id })
        assertEquals(10L, graph.rootNodeId)
        assertTrue(graph.graphJson[0].data.isRootNode)
        assertEquals("", graph.graphJson[0].data.parent)
        assertEquals("", graph.graphJson[0].data.xCoordinate)
        assertEquals(
            listOf(
                GraphChildAdjacency("11"),
                GraphRelationAdjacency("12", GraphRelationData(`$direction` = listOf("12", "10"))),
            ),
            graph.graphJson[0].adjacencies,
        )
        assertEquals(
            emptyList<GraphAdjacency>(),
            graph.graphJson[1].adjacencies,
        )
        assertEquals(23L, graph.lastReceived)
        assertEquals(7L, graph.ownerId)
        assertNull(graph.currentUser)
    }

    @Test
    fun `includes classification pairs metadata and per-cause correction and like flags`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case", ownerId = 7L)
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        val child = Cause(
            id = 11L,
            name = "Child",
            rcaCase = rcaCase,
            creatorId = 18L,
            likes = mutableListOf(3L, 9L),
        )
        rcaCase.problem = root
        rcaCase.causes.addAll(listOf(root, child))
        val parentClassification = classification(100L, "Impact", 1, "I", "Impact explanation")
        val childClassification = classification(101L, "Cost", 2, "C", "Cost explanation")
        child.classifications.add(
            ClassificationPair(id = 50L, parent = parentClassification, child = childClassification),
        )
        child.corrections.add(Correction(name = "Fix", description = "Description", cause = child))

        val graph = service.build(rcaCase, currentUserId = 9L, initialEventCursor = 4L)
        val node = graph.graphJson.single { it.id == "11" }

        assertEquals(listOf(listOf(100L, 101L)), node.data.classifications)
        assertTrue(node.data.isClassified)
        assertTrue(node.data.hasCorrections)
        assertEquals(2, node.data.likeCount)
        assertTrue(node.data.hasUserLiked)
        assertEquals("18", node.data.creatorId)
        assertEquals(listOf("100", "101"), graph.classifications.keys.toList())
        assertEquals("Impact explanation", graph.classifications.getValue("100").explanation)
        assertEquals(9L, graph.currentUser)
    }

    @Test
    fun `includes case classifications that are not yet assigned to a cause`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case", ownerId = 7L)
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        rcaCase.problem = root
        rcaCase.causes.add(root)
        val unusedClassification = classification(102L, "Unused", 1, "U", "Available for tagging")

        val graph = service.build(
            rcaCase,
            currentUserId = null,
            initialEventCursor = 0L,
            caseClassifications = listOf(unusedClassification),
        )

        assertEquals("Unused", graph.classifications.getValue("102").title)
    }

    @Test
    fun `handles missing graph identifiers and escapes text through Jackson serialization`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val root = Cause(id = 10L, name = "Root", rcaCase = rcaCase)
        val unsafeName = "Quote \" slash \\ newline\n tab\t"
        val child = Cause(id = 11L, name = unsafeName, rcaCase = rcaCase)
        val transient = Cause(name = "Transient", rcaCase = rcaCase)
        rcaCase.problem = root
        rcaCase.causes.addAll(listOf(root, child, transient))
        root.causeRelations.add(Relation(id = 1L, causeFrom = transient, causeTo = root))
        root.effectRelations.add(Relation(id = 2L, causeFrom = root, causeTo = child))
        val missingIdClassification = classification(null, "Not persisted", 1, "N", "Not persisted")
        child.classifications.add(
            ClassificationPair(
                id = null,
                parent = missingIdClassification,
                child = classification(101L, "Valid", 2, "V", "Valid"),
            ),
        )

        val graph = service.build(rcaCase, currentUserId = 11L, initialEventCursor = 0L)
        val json = ObjectMapper().writeValueAsString(graph)
        val tree = ObjectMapper().readTree(json)

        assertEquals(listOf("10", "11"), graph.graphJson.map { it.id })
        assertEquals(emptyList<List<Long>>(), graph.graphJson[1].data.classifications)
        assertTrue(graph.classifications.containsKey("101"))
        assertFalse(graph.classifications.containsKey("null"))
        assertTrue(json.contains("\"\$type\""), json)
        assertEquals("circle", tree.get("graphJson").get(0).get("data").get("\$type").asString())
        assertTrue(tree.get("graphJson").get(0).get("data").get("isRootNode").asBoolean())
        assertTrue(tree.get("graphJson").get(1).get("data").get("isClassified").asBoolean())
        assertEquals(unsafeName, tree.get("graphJson").get(1).get("name").asString())
        val adjacency = tree.get("graphJson").get(0).get("adjacencies").get(0)
        assertEquals("11", adjacency.get("nodeTo").asString())
        val direction = adjacency.get("data").get("\$direction")
        assertEquals(2, direction.size())
        assertEquals("11", direction.get(0).asString())
        assertEquals("10", direction.get(1).asString())
        assertFalse(tree.get("graphJson").get(1).get("data").get("hasUserLiked").asBoolean())
        assertEquals("Valid", tree.get("classifications").get("101").get("title").asString())
    }

    private fun classification(
        id: Long?,
        name: String,
        dimension: Int,
        abbreviation: String,
        explanation: String,
    ) = Classification(
        id = id,
        name = name,
        explanation = explanation,
        abbreviation = abbreviation,
        rcaCase = RcaCase(id = 1L, caseName = "Case"),
        creatorId = 1L,
        classificationDimension = dimension,
    )
}
