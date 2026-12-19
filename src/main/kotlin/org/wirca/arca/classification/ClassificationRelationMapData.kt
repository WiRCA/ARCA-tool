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

package org.wirca.arca.classification

import com.fasterxml.jackson.annotation.JsonProperty
import org.wirca.arca.cause.Cause
import org.wirca.arca.rcacase.RcaCase

/**
 * The data of the classification (dimension) diagram: how strongly classifications are connected through the causes
 * they have been assigned to. Described in `openapi.yaml`.
 */
data class ClassificationRelationMapData(
    val map: RelationMap,
    val classifications: Map<Long, ClassificationData>,
) {
    data class RelationMap(
        /** Relations between process areas, keyed by classification id. Each relation is present once. */
        val simpleRelations: Map<Long, Map<Long, RelationData>>,
        /** Relations between "parent:child" classification pairs, as one single-key object per source pair. */
        val pairRelations: List<Map<String, Map<String, RelationData>>>,
        /** Relations from process areas to the root problem. */
        val rootRelations: Map<Long, RelationData>,
    )

    data class RelationData(
        val strength: Int,
        val likes: Int,
        val corrections: Int,
        val name: String = "",
    ) {
        operator fun plus(other: RelationData) = copy(
            strength = strength + other.strength,
            likes = likes + other.likes,
            corrections = corrections + other.corrections,
        )
    }

    data class ClassificationData(
        val id: Long,
        val title: String,
        val dimension: ClassificationDimensionId,
        val abbreviation: String,
        val explanation: String,
        /** The number of relations and likes of the causes in this process area. */
        val relevance: Int,
        val causeNames: Map<Long, CauseData>,
    )

    data class CauseData(val name: String, val neighbourCauseIds: Map<Long, NeighbourData>)

    data class NeighbourData(val name: String, @get:JsonProperty("isProblem") val isProblem: Boolean = false)

    private data class PairKey(val parentId: Long, val childId: Long) : Comparable<PairKey> {
        override fun compareTo(other: PairKey) = compareValuesBy(this, other, PairKey::parentId, PairKey::childId)

        override fun toString() = "$parentId:$childId"
    }

    companion object {
        fun fromCase(rcaCase: RcaCase): ClassificationRelationMapData = fromCases(listOf(rcaCase))

        fun fromCases(rcaCases: Collection<RcaCase>): ClassificationRelationMapData {
            val normalizer = ClassificationNormalizer()
            val simple = sortedMapOf<Long, MutableMap<Long, RelationData>>()
            val pairs = sortedMapOf<PairKey, MutableMap<PairKey, RelationData>>()
            val roots = sortedMapOf<Long, RelationData>()
            val causes = rcaCases.flatMap { it.causes }.sortedBy { it.id }

            val pairsByCause = causes.associateWith { cause ->
                cause.orderedClassifications().map { normalizer.normalize(it.parent) to normalizer.normalize(it.child) }
            }
            fun keys(cause: Cause) = pairsByCause[cause].orEmpty().map { (parent, child) ->
                PairKey(requireNotNull(parent.id), requireNotNull(child.id))
            }

            causes.forEach { causeTo ->
                causeTo.causeRelations.sortedBy { it.id }.forEach { relation ->
                    val causeFrom = relation.causeFrom
                    val data = RelationData(
                        strength = 1,
                        likes = causeFrom.likes.size + causeTo.likes.size,
                        corrections = causeFrom.corrections.size + causeTo.corrections.size,
                    )
                    keys(causeFrom).forEach { from ->
                        if (causeTo == causeTo.rcaCase?.problem) {
                            roots.merge(from.parentId, data, RelationData::plus)
                        }
                        keys(causeTo).forEach { to ->
                            // Relations have no direction here, so always store them under the smaller key.
                            val first = minOf(from, to)
                            val second = maxOf(from, to)
                            simple.getOrPut(first.parentId) { sortedMapOf() }
                                .merge(second.parentId, data, RelationData::plus)
                            pairs.getOrPut(first) { sortedMapOf() }.merge(second, data, RelationData::plus)
                        }
                    }
                }
            }

            return ClassificationRelationMapData(
                RelationMap(
                    simpleRelations = simple,
                    pairRelations = pairs.map { (first, related) ->
                        mapOf(first.toString() to related.mapKeys { it.key.toString() })
                    },
                    rootRelations = roots,
                ),
                classificationData(pairsByCause),
            )
        }

        private fun classificationData(
            pairsByCause: Map<Cause, List<Pair<Classification, Classification>>>,
        ): Map<Long, ClassificationData> {
            val causesByArea = mutableMapOf<Classification, MutableSet<Cause>>()
            pairsByCause.forEach { (cause, pairs) ->
                pairs.forEach { (parent, _) -> causesByArea.getOrPut(parent) { linkedSetOf() }.add(cause) }
            }
            return pairsByCause.values.flatten()
                .flatMap { (parent, child) -> listOf(parent, child) }
                .distinct()
                .associate { classification ->
                    val causes = causesByArea[classification].orEmpty()
                    val id = requireNotNull(classification.id)
                    id to ClassificationData(
                        id = id,
                        title = classification.name,
                        dimension = classification.dimension,
                        abbreviation = classification.abbreviation,
                        explanation = classification.explanation,
                        relevance = causes.sumOf { it.effectRelations.size + it.causeRelations.size + it.likes.size },
                        causeNames = causes.associate { cause ->
                            requireNotNull(cause.id) to CauseData(
                                cause.name,
                                cause.getAllRelatedCauses().associate {
                                    requireNotNull(it.id) to NeighbourData(it.name, isProblem = it == it.rcaCase?.problem)
                                },
                            )
                        },
                    )
                }
                .toSortedMap()
        }
    }
}
