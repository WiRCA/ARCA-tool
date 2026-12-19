package org.wirca.arca.cause

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.query
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import java.sql.Types
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class CauseAccess(
    val caseId: Long,
    val caseOwnerId: Long,
    val isCasePublic: Boolean,
    val creatorId: Long,
    val isRootCause: Boolean,
    val anonymousEditing: Boolean = false,
)

data class CauseLikeState(
    val count: Int,
    val hasLiked: Boolean,
    val isOwner: Boolean,
)

data class CauseEventNode(
    val id: Long,
    val name: String,
    val creatorId: Long?,
    val x: Int,
    val y: Int,
    val isRootCause: Boolean = false,
)

private data class ChildParentLayout(
    val caseId: Long,
    val childCount: Int,
    val x: Int,
    val y: Int,
)

@Repository
class CauseRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun createRoot(rcaCaseId: Long, name: String, creatorId: Long): Cause {
        val updated = now()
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

    @Transactional(transactionManager = "mainDbTransactionManager")
    /** An anonymous visitor creates causes without a [creatorId]. */
    fun createChild(parentCauseId: Long, name: String, creatorId: Long?): Long {
        val parent = jdbcTemplate.query(
            """
                SELECT c.rcaCaseId,
                    (SELECT COUNT(*) FROM relation WHERE causeTo = c.id) AS childCount,
                    c.xCoordinate, c.yCoordinate,
                    CASE WHEN r.problemId = c.id THEN TRUE ELSE FALSE END AS isRootCause
                FROM cause c
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.id = ?
            """.trimIndent(),
            { rs, _ ->
                ChildParentLayout(
                    caseId = rs.getLong("rcaCaseId"),
                    childCount = rs.getInt("childCount"),
                    x = if (rs.getBoolean("isRootCause")) 0 else rs.getInt("xCoordinate"),
                    y = if (rs.getBoolean("isRootCause")) 0 else rs.getInt("yCoordinate"),
                )
            },
            parentCauseId,
        ).firstOrNull() ?: throw NoSuchElementException("Parent cause $parentCauseId does not exist")

        val childCountAfterInsert = parent.childCount + 1
        val angle = childCountAfterInsert * PI * 0.25
        val x = parent.x + Math.round(150.0 * cos(angle)).toInt()
        val y = parent.y + Math.round(150.0 * sin(angle)).toInt()
        val updated = now()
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
                setObject(2, creatorId, Types.BIGINT)
                setLong(3, parent.caseId)
                setObject(4, updated)
                setInt(5, StatusOfCause.DETECTED.value)
                setInt(6, x)
                setInt(7, y)
            }
        }, keyHolder)
        val childId = keyHolder.key?.toLong()
            ?: error("Creating child cause under $parentCauseId returned no generated id")
        jdbcTemplate.update(
            "INSERT INTO relation (causeFrom, causeTo) VALUES (?, ?)",
            childId,
            parentCauseId,
        )
        touchCaseOf(childId, updated)
        return childId
    }

    /** The case list shows and sorts by the time when the case or one of its causes was last changed. */
    private fun touchCaseOf(causeId: Long, updated: LocalDateTime) {
        jdbcTemplate.update(
            "UPDATE rcacase SET updated = ? WHERE id = (SELECT rcaCaseId FROM cause WHERE id = ?)",
            updated,
            causeId,
        )
    }

    @Transactional(transactionManager = "mainDbTransactionManager")
    fun deleteCause(causeId: Long, userId: Long): Boolean {
        val deletable = jdbcTemplate.query(
            """
                SELECT c.id
                FROM cause c
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.id = ?
                  AND c.id <> COALESCE(r.problemId, -1)
                  AND (c.creatorId = ? OR r.ownerId = ?)
                FOR UPDATE
            """.trimIndent(),
            { rs, _ -> rs.getLong("id") },
            causeId,
            userId,
            userId,
        ).firstOrNull() ?: return false

        jdbcTemplate.update("UPDATE classification SET cause_id = NULL WHERE cause_id = ?", deletable)
        jdbcTemplate.update("DELETE FROM cause_classificationpair WHERE cause_id = ?", deletable)
        jdbcTemplate.update("DELETE FROM causelikes WHERE causeId = ?", deletable)
        jdbcTemplate.update(
            "DELETE FROM correctioncomments WHERE correctionId IN (SELECT id FROM correction WHERE causeId = ?)",
            deletable,
        )
        jdbcTemplate.update(
            "DELETE FROM correctionlikes WHERE correctionId IN (SELECT id FROM correction WHERE causeId = ?)",
            deletable,
        )
        jdbcTemplate.update("DELETE FROM correction WHERE causeId = ?", deletable)
        jdbcTemplate.update("DELETE FROM relation WHERE causeFrom = ? OR causeTo = ?", deletable, deletable)
        return jdbcTemplate.update("DELETE FROM cause WHERE id = ?", deletable) == 1
    }

    fun findAccess(causeId: Long): CauseAccess? =
        jdbcTemplate.query(
            """
                SELECT c.rcaCaseId, r.ownerId, r.isCasePublic, r.anonymousEditing, c.creatorId, (r.problemId = c.id) AS isRootCause
                FROM cause c
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.id = ?
            """.trimIndent(),
            *arrayOf(causeId),
        ) { rs, _ ->
            CauseAccess(
                caseId = rs.getLong("rcaCaseId"),
                caseOwnerId = rs.getLong("ownerId"),
                isCasePublic = rs.getBoolean("isCasePublic"),
                anonymousEditing = rs.getBoolean("anonymousEditing"),
                creatorId = rs.getLong("creatorId"),
                isRootCause = rs.getBoolean("isRootCause"),
            )
        }.firstOrNull()

    fun findEventNode(causeId: Long): CauseEventNode? =
        jdbcTemplate.query(
            """
                SELECT c.id, c.name, c.creatorId, c.xCoordinate, c.yCoordinate,
                    CASE WHEN r.problemId = c.id THEN TRUE ELSE FALSE END AS isRootCause
                FROM cause c
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.id = ?
            """.trimIndent(),
            { rs, _ ->
                val creatorId = rs.getLong("creatorId").let { if (rs.wasNull()) null else it }
                CauseEventNode(
                    id = rs.getLong("id"),
                    name = rs.getString("name") ?: "",
                    creatorId = creatorId,
                    x = rs.getInt("xCoordinate"),
                    y = rs.getInt("yCoordinate"),
                    isRootCause = rs.getBoolean("isRootCause"),
                )
            },
            causeId,
        ).firstOrNull()

    @Transactional(transactionManager = "mainDbTransactionManager")
    fun rename(causeId: Long, name: String, userId: Long): Int {
        val updated = now()
        val renamed = jdbcTemplate.update(
            """
                UPDATE cause SET name = ?, updated = ?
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
            updated,
            causeId,
            causeId,
            userId,
            userId,
        )
        if (renamed > 0) touchCaseOf(causeId, updated)
        return renamed
    }

    @Transactional(transactionManager = "mainDbTransactionManager")
    fun updateCoordinates(causeId: Long, x: Int, y: Int): Int {
        val updated = now()
        val moved = jdbcTemplate.update(
            "UPDATE cause SET xCoordinate = ?, yCoordinate = ?, updated = ? WHERE id = ?",
            x,
            y,
            updated,
            causeId,
        )
        if (moved > 0) touchCaseOf(causeId, updated)
        return moved
    }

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
            *arrayOf(causeId, causeId, userId, causeId),
        ) { rs, _ ->
            CauseLikeState(
                count = rs.getInt("likeCount"),
                hasLiked = rs.getBoolean("hasLiked"),
                isOwner = userId == ownerId,
            )
        }.firstOrNull()
}

/** The current time as the database stores it: PostgreSQL and H2 keep microseconds, and Linux clocks give nanoseconds. */
private fun now(): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS)
