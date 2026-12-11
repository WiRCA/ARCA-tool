/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.wirca.arca.rcacase

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.stereotype.Service
import org.wirca.arca.cause.Cause
import org.wirca.arca.classification.Classification
import org.wirca.arca.classification.ClassificationDimensionId
import org.wirca.arca.classification.ClassificationPair
import org.wirca.arca.classification.dimension

data class RcaCaseGraphBootstrapData(
    val currentUser: Long?,
    val ownerId: Long,
    val graphJson: List<GraphCauseNode>,
    val lastReceived: Long,
    val rootNodeId: Long?,
    val classifications: Map<String, GraphClassification>,
)

data class GraphCauseNode(
    val id: String,
    val name: String,
    val data: GraphCauseData,
    val adjacencies: List<GraphAdjacency>,
)

data class GraphCauseData(
    val hasCorrections: Boolean,
    @get:JsonProperty("isClassified")
    val isClassified: Boolean,
    @get:JsonProperty("isRootNode")
    val isRootNode: Boolean,
    @get:JsonProperty("\$type")
    val `$type`: String = "circle",
    @get:JsonProperty("\$dim")
    val `$dim`: Int = 1,
    val parent: String,
    val creatorId: String,
    val xCoordinate: Any,
    val yCoordinate: Any,
    val likeCount: Int,
    val hasUserLiked: Boolean,
    val classifications: List<List<Long>>,
)

sealed interface GraphAdjacency {
    val nodeTo: String
}

data class GraphChildAdjacency(
    override val nodeTo: String,
) : GraphAdjacency

data class GraphRelationAdjacency(
    override val nodeTo: String,
    val data: GraphRelationData,
) : GraphAdjacency

data class GraphRelationData(
    @get:JsonProperty("\$type")
    val `$type`: String = "relationArrow",
    @get:JsonProperty("\$direction")
    val `$direction`: List<String>,
    @get:JsonProperty("\$dim")
    val `$dim`: Int = 15,
    @get:JsonProperty("\$color")
    val `$color`: String = "#23A4FF",
    val weight: Int = 1,
)

data class GraphClassification(
    val id: Long,
    val title: String,
    val dimension: ClassificationDimensionId,
    val abbreviation: String,
    val explanation: String,
)

@Service
class RcaCaseGraphBootstrapService {

    fun build(
        rcaCase: RcaCase,
        currentUserId: Long?,
        initialEventCursor: Long,
        caseClassifications: Collection<Classification> = emptyList(),
    ): RcaCaseGraphBootstrapData {
        require(initialEventCursor >= 0) { "Initial event cursor cannot be negative" }

        val causes = rcaCase.causes
            .filter { it.id != null }
            .sortedWith(causeComparator)
        val nodes = causes.map { cause ->
            val id = requireNotNull(cause.id)
            val parentId = cause.getParent()?.id
            val pairs = orderedPairs(cause)
                .mapNotNull { pair ->
                    val parent = pair.parent.id
                    val child = pair.child.id
                    if (parent == null || child == null) null else listOf(parent, child)
                }

            val children = cause.getCauses()
                .filter { it.id != null }
                .sortedWith(causeComparator)
                .map { child -> GraphChildAdjacency(requireNotNull(child.id).toString()) }
            val relations = cause.getRelations()
                .filter { it.id != null }
                .sortedWith(causeComparator)
                .map { target ->
                    val targetId = requireNotNull(target.id).toString()
                    GraphRelationAdjacency(
                        nodeTo = targetId,
                        data = GraphRelationData(
                            `$direction` = listOf(targetId, id.toString()),
                        ),
                    )
                }

            GraphCauseNode(
                id = id.toString(),
                name = cause.name,
                data = GraphCauseData(
                    hasCorrections = cause.corrections.isNotEmpty(),
                    isClassified = cause.classifications.isNotEmpty(),
                    isRootNode = cause == rcaCase.problem,
                    parent = parentId?.toString() ?: "",
                    creatorId = cause.creatorId.toString(),
                    xCoordinate = if (cause == rcaCase.problem) "" else cause.xCoordinate,
                    yCoordinate = if (cause == rcaCase.problem) "" else cause.yCoordinate,
                    likeCount = cause.likes.size,
                    hasUserLiked = currentUserId != null && cause.likes.contains(currentUserId),
                    classifications = pairs,
                ),
                adjacencies = children + relations,
            )
        }

        val classifications = (caseClassifications + causes
            .flatMap(::orderedPairs)
            .flatMap { listOf(it.parent, it.child) })
            .mapNotNull { classification ->
                classification.id?.let { id ->
                    id to GraphClassification(
                        id = id,
                        title = classification.name,
                        dimension = classification.dimension,
                        abbreviation = classification.abbreviation,
                        explanation = classification.explanation,
                    )
                }
            }
            .distinctBy { it.first }
            .sortedBy { it.first }
            .associateTo(linkedMapOf()) { (id, classification) -> id.toString() to classification }

        return RcaCaseGraphBootstrapData(
            currentUser = currentUserId,
            ownerId = rcaCase.ownerId,
            graphJson = nodes,
            lastReceived = initialEventCursor,
            rootNodeId = rcaCase.problem?.id,
            classifications = classifications,
        )
    }

    private companion object {
        val causeComparator = compareBy<Cause>({ it.id == null }, { it.id ?: Long.MAX_VALUE }, { it.name })
        val classificationPairComparator = compareBy<ClassificationPair>(
            { it.id == null },
            { it.id ?: Long.MAX_VALUE },
            { it.parent.id == null },
            { it.parent.id ?: Long.MAX_VALUE },
            { it.child.id == null },
            { it.child.id ?: Long.MAX_VALUE },
            { it.parent.name },
            { it.parent.classificationDimension },
            { it.parent.abbreviation },
            { it.parent.explanation },
            { it.child.name },
            { it.child.classificationDimension },
            { it.child.abbreviation },
            { it.child.explanation },
        )
    }

    private fun orderedPairs(cause: Cause): List<ClassificationPair> =
        cause.classifications.sortedWith(classificationPairComparator)
}
