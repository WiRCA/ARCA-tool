package org.wirca.arca.cause

import com.fasterxml.jackson.annotation.JsonProperty
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.query
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository

data class CorrectionAccess(
    val caseId: Long,
    val caseOwnerId: Long,
    val isCasePublic: Boolean,
)

data class CorrectionLikeState(
    val count: Int,
    @get:JsonProperty("hasliked")
    val hasLiked: Boolean,
    @get:JsonProperty("isowner")
    val isOwner: Boolean,
)

data class CorrectionSummary(
    val id: Long,
    val name: String,
    val description: String,
    val likeCount: Int,
    val hasLiked: Boolean,
)

@Repository
class CorrectionRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun createForCause(causeId: Long, name: String, description: String): Long? {
        val keyHolder = GeneratedKeyHolder()
        val inserted = jdbcTemplate.update({ connection ->
            connection.prepareStatement(
                """
                    INSERT INTO correction (causeId, name, description, statusValue)
                    SELECT ?, ?, ?, ?
                    WHERE EXISTS (SELECT 1 FROM cause WHERE id = ?)
                """.trimIndent(),
                arrayOf("id"),
            ).apply {
                setLong(1, causeId)
                setString(2, name)
                setString(3, description)
                setInt(4, StatusOfCorrection.IDEA.value)
                setLong(5, causeId)
            }
        }, keyHolder)
        return if (inserted == 1) keyHolder.key?.toLong() else null
    }

    fun findByCauseId(causeId: Long, userId: Long?): List<CorrectionSummary> =
        jdbcTemplate.query(
            """
                SELECT x.id, x.name, x.description,
                    (SELECT COUNT(*) FROM correctionlikes l WHERE l.correctionId = x.id) AS likeCount,
                    EXISTS(
                        SELECT 1 FROM correctionlikes l
                        WHERE l.correctionId = x.id AND l.userId = ?
                    ) AS hasLiked
                FROM correction x
                WHERE x.causeId = ?
                ORDER BY x.id
            """.trimIndent(),
            *arrayOf(userId, causeId),
        ) { rs, _ ->
            CorrectionSummary(
                id = rs.getLong("id"),
                name = rs.getString("name"),
                description = rs.getString("description"),
                likeCount = rs.getInt("likeCount"),
                hasLiked = rs.getBoolean("hasLiked"),
            )
        }

    fun findAccess(correctionId: Long): CorrectionAccess? =
        jdbcTemplate.query(
            """
                SELECT c.rcaCaseId, r.ownerId, r.isCasePublic
                FROM correction x
                JOIN cause c ON c.id = x.causeId
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE x.id = ?
            """.trimIndent(),
            *arrayOf(correctionId),
        ) { rs, _ ->
            CorrectionAccess(
                caseId = rs.getLong("rcaCaseId"),
                caseOwnerId = rs.getLong("ownerId"),
                isCasePublic = rs.getBoolean("isCasePublic"),
            )
        }.firstOrNull()

    fun addLike(correctionId: Long, userId: Long, allowDuplicate: Boolean = false): Int =
        jdbcTemplate.update(
            """
                INSERT INTO correctionlikes (correctionId, userId)
                SELECT ?, ?
                WHERE EXISTS (SELECT 1 FROM correction WHERE id = ?)
                  AND (? = TRUE OR NOT EXISTS (
                      SELECT 1 FROM correctionlikes WHERE correctionId = ? AND userId = ?
                  ))
            """.trimIndent(),
            correctionId,
            userId,
            correctionId,
            allowDuplicate,
            correctionId,
            userId,
        )

    fun removeLike(correctionId: Long, userId: Long): Int =
        jdbcTemplate.update(
            """
                DELETE FROM correctionlikes
                WHERE id = (
                    SELECT id FROM correctionlikes
                    WHERE correctionId = ? AND userId = ?
                    ORDER BY id
                    LIMIT 1
                )
            """.trimIndent(),
            correctionId,
            userId,
        )

    fun findLikeState(correctionId: Long, userId: Long, ownerId: Long): CorrectionLikeState? =
        jdbcTemplate.query(
            """
                SELECT
                    (SELECT COUNT(*) FROM correctionlikes WHERE correctionId = ?) AS likeCount,
                    EXISTS(SELECT 1 FROM correctionlikes WHERE correctionId = ? AND userId = ?) AS hasLiked
                FROM correction WHERE id = ?
            """.trimIndent(),
            *arrayOf(correctionId, correctionId, userId, correctionId),
        ) { rs, _ ->
            CorrectionLikeState(
                count = rs.getInt("likeCount"),
                hasLiked = rs.getBoolean("hasLiked"),
                isOwner = userId == ownerId,
            )
        }.firstOrNull()
}
