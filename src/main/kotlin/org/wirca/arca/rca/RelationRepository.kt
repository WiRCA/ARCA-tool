package org.wirca.arca.rca

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository

@Repository
class RelationRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun create(causeFrom: Cause, causeTo: Cause): Relation {
        val fromId = causeFrom.id ?: throw IllegalArgumentException("Source cause must have an id")
        val toId = causeTo.id ?: throw IllegalArgumentException("Target cause must have an id")
        require(fromId != toId) { "A cause cannot be related to itself" }

        val keyHolder = GeneratedKeyHolder()
        jdbcTemplate.update({ connection ->
            connection.prepareStatement(
                "INSERT INTO relation (causeFrom, causeTo) VALUES (?, ?)",
                arrayOf("id"),
            ).apply {
                setLong(1, fromId)
                setLong(2, toId)
            }
        }, keyHolder)
        val relation = Relation(keyHolder.key?.toLong(), causeFrom, causeTo)
        causeTo.causeRelations.add(relation)
        causeFrom.effectRelations.add(relation)
        return relation
    }

    fun delete(relation: Relation) {
        val id = relation.id ?: throw IllegalArgumentException("Relation must have an id")
        jdbcTemplate.update("DELETE FROM relation WHERE id = ?", id)
        relation.detach()
    }
}
