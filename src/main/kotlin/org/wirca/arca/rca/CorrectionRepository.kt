package org.wirca.arca.rca

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Repository

data class CorrectionAccess(
    val caseId: Long,
    val caseOwnerId: Long,
    val isCasePublic: Boolean,
)

data class CorrectionLikeState(
    val count: Int,
    val hasLiked: Boolean,
    val isOwner: Boolean,
)

@Repository
class CorrectionRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun findAccess(correctionId: Long): CorrectionAccess? =
        jdbcTemplate.query(
            """
                SELECT c.rcaCaseId, r.ownerId, r.isCasePublic
                FROM correction x
                JOIN cause c ON c.id = x.causeId
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE x.id = ?
            """.trimIndent(),
            arrayOf(correctionId),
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
            arrayOf(correctionId, correctionId, userId, correctionId),
        ) { rs, _ ->
            CorrectionLikeState(
                count = rs.getInt("likeCount"),
                hasLiked = rs.getBoolean("hasLiked"),
                isOwner = userId == ownerId,
            )
        }.firstOrNull()
}
