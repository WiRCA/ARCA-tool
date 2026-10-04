package org.wirca.arca.rca

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

data class CauseAccess(
    val caseId: Long,
    val caseOwnerId: Long,
    val isCasePublic: Boolean,
    val creatorId: Long,
    val isRootCause: Boolean,
)

data class CauseLikeState(
    val count: Int,
    val hasLiked: Boolean,
    val isOwner: Boolean,
)

@Repository
class CauseRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun createRoot(rcaCaseId: Long, name: String, creatorId: Long): Cause {
        val updated = LocalDateTime.now()
        val keyHolder = GeneratedKeyHolder()
        jdbcTemplate.update({ connection ->
            connection.prepareStatement(
                """
                    INSERT INTO cause (name, creatorId, rcaCaseId, updated, statusValue, xCoordinate, yCoordinate)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf("id"),
            ).apply {
                setString(1, name)
                setLong(2, creatorId)
                setLong(3, rcaCaseId)
                setObject(4, updated)
                setInt(5, StatusOfCause.DETECTED.value)
                setInt(6, 100)
                setInt(7, 100)
            }
        }, keyHolder)
        val id = keyHolder.key?.toLong()
            ?: error("Creating root cause returned no generated id for RCA case $rcaCaseId")
        return Cause(id = id, name = name, creatorId = creatorId, updated = updated)
    }

    fun findAccess(causeId: Long): CauseAccess? =
        jdbcTemplate.query(
            """
                SELECT c.rcaCaseId, r.ownerId, r.isCasePublic, c.creatorId, (r.problemId = c.id) AS isRootCause
                FROM cause c
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.id = ?
            """.trimIndent(),
            arrayOf(causeId),
        ) { rs, _ ->
            CauseAccess(
                caseId = rs.getLong("rcaCaseId"),
                caseOwnerId = rs.getLong("ownerId"),
                isCasePublic = rs.getBoolean("isCasePublic"),
                creatorId = rs.getLong("creatorId"),
                isRootCause = rs.getBoolean("isRootCause"),
            )
        }.firstOrNull()

    fun rename(causeId: Long, name: String, userId: Long): Int =
        jdbcTemplate.update(
            """
                UPDATE cause SET name = ?
                WHERE id = ?
                  AND id <> COALESCE(
                      (SELECT problemId FROM rcacase WHERE id = (SELECT rcaCaseId FROM cause WHERE id = ?)),
                      -1
                  )
                  AND (
                      creatorId = ?
                      OR rcaCaseId IN (SELECT id FROM rcacase WHERE ownerId = ?)
                  )
            """.trimIndent(),
            name,
            causeId,
            causeId,
            userId,
            userId,
        )

    fun updateCoordinates(causeId: Long, x: Int, y: Int): Int =
        jdbcTemplate.update(
            "UPDATE cause SET xCoordinate = ?, yCoordinate = ? WHERE id = ?",
            x,
            y,
            causeId,
        )

    fun addLike(causeId: Long, userId: Long, allowDuplicate: Boolean = false): Int =
        jdbcTemplate.update(
            """
                INSERT INTO causelikes (causeId, userId)
                SELECT ?, ?
                WHERE EXISTS (SELECT 1 FROM cause WHERE id = ?)
                  AND (? = TRUE OR NOT EXISTS (
                      SELECT 1 FROM causelikes WHERE causeId = ? AND userId = ?
                  ))
            """.trimIndent(),
            causeId,
            userId,
            causeId,
            allowDuplicate,
            causeId,
            userId,
        )

    fun removeLike(causeId: Long, userId: Long): Int =
        jdbcTemplate.update(
            """
                DELETE FROM causelikes
                WHERE id = (
                    SELECT id FROM causelikes
                    WHERE causeId = ? AND userId = ?
                    ORDER BY id
                    LIMIT 1
                )
            """.trimIndent(),
            causeId,
            userId,
        )

    fun findLikeState(causeId: Long, userId: Long, ownerId: Long): CauseLikeState? =
        jdbcTemplate.query(
            """
                SELECT
                    (SELECT COUNT(*) FROM causelikes WHERE causeId = ?) AS likeCount,
                    EXISTS(SELECT 1 FROM causelikes WHERE causeId = ? AND userId = ?) AS hasLiked
                FROM cause WHERE id = ?
            """.trimIndent(),
            arrayOf(causeId, causeId, userId, causeId),
        ) { rs, _ ->
            CauseLikeState(
                count = rs.getInt("likeCount"),
                hasLiked = rs.getBoolean("hasLiked"),
                isOwner = userId == ownerId,
            )
        }.firstOrNull()
}
