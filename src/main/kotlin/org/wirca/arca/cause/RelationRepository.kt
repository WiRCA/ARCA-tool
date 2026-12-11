package org.wirca.arca.cause

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository

@Repository
class RelationRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun createByCauseIds(causeFromId: Long, causeToId: Long): Int =
        jdbcTemplate.update(
            """
                INSERT INTO relation (causeFrom, causeTo)
                SELECT causeFrom.id, causeTo.id
                FROM cause causeFrom
                JOIN cause causeTo ON causeTo.id = ?
                WHERE causeFrom.id = ?
                  AND causeFrom.id <> causeTo.id
                  AND causeFrom.rcaCaseId = causeTo.rcaCaseId
            """.trimIndent(),
            causeToId,
            causeFromId,
        )

    /** Deletes one relation between the causes regardless of its direction, preferring the given direction. */
    fun deleteByCauseIds(causeFromId: Long, causeToId: Long): Int =
        jdbcTemplate.update(
            """
                DELETE FROM relation
                WHERE id = (
                    SELECT id FROM relation
                    WHERE (causeFrom = ? AND causeTo = ?) OR (causeTo = ? AND causeFrom = ?)
                    ORDER BY CASE WHEN causeFrom = ? THEN 0 ELSE 1 END, id
                    LIMIT 1
                )
            """.trimIndent(),
            causeFromId,
            causeToId,
            causeFromId,
            causeToId,
            causeFromId,
        )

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
