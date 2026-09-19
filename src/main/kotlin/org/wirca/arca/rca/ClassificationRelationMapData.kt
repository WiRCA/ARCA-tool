package org.wirca.arca.rca

data class ClassificationRelationMapData(
    val simpleRelations: Map<String, Map<String, RelationData>>,
    val pairRelations: Map<String, Map<String, RelationData>>,
    val rootRelations: Map<String, RelationData>,
) {
    data class RelationData(
        val strength: Int,
        val likes: Int,
        val corrections: Int = 0,
        val name: String = "",
    )

    fun toJson(): String =
        """{"map":{"simpleRelations":{},"pairRelations":${pairRelations.toNestedJson()},"rootRelations":${rootRelations.toRelationJson()}}}"""

    companion object {
        fun fromCase(rcaCase: RcaCase): ClassificationRelationMapData {
            val simple = linkedMapOf<String, MutableMap<String, RelationData>>()
            val pairs = linkedMapOf<String, MutableMap<String, RelationData>>()
            val roots = linkedMapOf<String, RelationData>()

            rcaCase.causes
                .flatMap { cause -> cause.causeRelations.sortedBy { it.id ?: Long.MAX_VALUE }.map { cause to it } }
                .forEach { (causeTo, relation) ->
                    val causeFrom = relation.causeFrom
                    val fromPairs = causeFrom.orderedClassifications()
                    val toPairs = causeTo.orderedClassifications()
                    fromPairs.forEach { from ->
                        if (causeTo == rcaCase.problem) {
                            roots.merge(
                                from.parent.id.toString(),
                                RelationData(1, causeFrom.likes.size + causeTo.likes.size),
                            ) { a, b -> a.copy(strength = a.strength + b.strength, likes = a.likes + b.likes) }
                        }
                        toPairs.forEach { to ->
                            val ids = listOf(from.id ?: Long.MAX_VALUE, to.id ?: Long.MAX_VALUE).sorted()
                            pairs.getOrPut("${ids[0]}:${ids[1]}") { linkedMapOf() }.merge(
                                "${to.parent.id}:${to.child.id}",
                                RelationData(1, causeFrom.likes.size + causeTo.likes.size),
                            ) { a, b -> a.copy(strength = a.strength + b.strength, likes = a.likes + b.likes) }
                        }
                    }
                }
            return ClassificationRelationMapData(simple, pairs, roots)
        }
    }
}

private fun Map<String, Map<String, ClassificationRelationMapData.RelationData>>.toNestedJson(): String =
    entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (key, values) ->
        "\"$key\":${values.toRelationJson()}"
    }

private fun Map<String, ClassificationRelationMapData.RelationData>.toRelationJson(): String =
    entries.joinToString(prefix = "{", postfix = "}", separator = ",") { (key, value) ->
        "\"$key\":{\"strength\":${value.strength},\"likes\":${value.likes},\"corrections\":${value.corrections},\"name\":\"${value.name}\"}"
    }
