package org.wirca.arca.monitoring

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.query
import org.springframework.stereotype.Repository
import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.cause.StatusOfCorrection

data class MonitoringCauseRow(
    val id: Long,
    val name: String,
    val caseName: String,
    val caseId: Long,
    val ownerId: Long,
    val status: StatusOfCause,
    val likes: Int,
    val correctionCount: Int,
    val hasLiked: Boolean = false,
)

data class MonitoringCorrectionRow(
    val id: Long,
    val causeId: Long,
    val name: String,
    val description: String,
    val caseName: String,
    val caseId: Long,
    val ownerId: Long,
    val status: StatusOfCorrection,
    val likes: Int,
    val hasLiked: Boolean = false,
)

@Repository
class MonitoringRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun findCauses(
        caseIds: Collection<Long>,
        statuses: Collection<StatusOfCause>,
        userId: Long? = null,
    ): List<MonitoringCauseRow> {
        if (caseIds.isEmpty()) return emptyList()
        val params = mutableListOf<Any>(userId ?: NO_USER).apply { addAll(caseIds) }
        val casePlaceholders = caseIds.joinToString { "?" }
        val statusClause = if (statuses.isEmpty()) "" else {
            params.addAll(statuses.map { it.value })
            " AND c.statusValue IN (${statuses.joinToString { "?" }})"
        }
        return jdbcTemplate.query(
            """
                SELECT c.id, c.name, c.rcaCaseId, r.name AS caseName, r.ownerId, c.statusValue,
                       (SELECT COUNT(*) FROM causelikes l WHERE l.causeId = c.id) AS likes,
                       (SELECT COUNT(*) FROM causelikes l WHERE l.causeId = c.id AND l.userId = ?) AS ownLikes,
                       (SELECT COUNT(*) FROM correction x WHERE x.causeId = c.id) AS correctionCount
                FROM cause c
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.rcaCaseId IN ($casePlaceholders)$statusClause
                ORDER BY c.id ASC
            """.trimIndent(),
            *params.toTypedArray(),
        ) { rs, _ ->
            MonitoringCauseRow(
                rs.getLong("id"),
                rs.getString("name") ?: "",
                rs.getString("caseName") ?: "",
                rs.getLong("rcaCaseId"),
                rs.getLong("ownerId"),
                StatusOfCause.entries.firstOrNull { it.value == rs.getInt("statusValue") } ?: StatusOfCause.DETECTED,
                rs.getInt("likes"),
                rs.getInt("correctionCount"),
                rs.getInt("ownLikes") > 0,
            )
        }
    }

    fun findCorrections(
        caseIds: Collection<Long>,
        statuses: Collection<StatusOfCorrection>,
        userId: Long? = null,
    ): List<MonitoringCorrectionRow> {
        if (caseIds.isEmpty()) return emptyList()
        val params = mutableListOf<Any>(userId ?: NO_USER).apply { addAll(caseIds) }
        val casePlaceholders = caseIds.joinToString { "?" }
        val statusClause = if (statuses.isEmpty()) "" else {
            params.addAll(statuses.map { it.value })
            " AND x.statusValue IN (${statuses.joinToString { "?" }})"
        }
        return jdbcTemplate.query(
            """
                SELECT x.id, x.causeId, x.name, x.description, c.rcaCaseId, r.name AS caseName, r.ownerId, x.statusValue,
                       (SELECT COUNT(*) FROM correctionlikes l WHERE l.correctionId = x.id) AS likes,
                       (SELECT COUNT(*) FROM correctionlikes l WHERE l.correctionId = x.id AND l.userId = ?) AS ownLikes
                FROM correction x
                JOIN cause c ON c.id = x.causeId
                JOIN rcacase r ON r.id = c.rcaCaseId
                WHERE c.rcaCaseId IN ($casePlaceholders)$statusClause
                ORDER BY x.id ASC
            """.trimIndent(),
            *params.toTypedArray(),
        ) { rs, _ ->
            MonitoringCorrectionRow(
                rs.getLong("id"),
                rs.getLong("causeId"),
                rs.getString("name") ?: "",
                rs.getString("description") ?: "",
                rs.getString("caseName") ?: "",
                rs.getLong("rcaCaseId"),
                rs.getLong("ownerId"),
                StatusOfCorrection.entries.firstOrNull { it.value == rs.getInt("statusValue") } ?: StatusOfCorrection.IDEA,
                rs.getInt("likes"),
                rs.getInt("ownLikes") > 0,
            )
        }
    }

    fun findPublicCaseIds(): List<Long> =
        jdbcTemplate.queryForList("SELECT id FROM rcacase WHERE isCasePublic = TRUE ORDER BY id", Long::class.java)
            .filterNotNull()

    fun updateCauseStatus(causeId: Long, status: StatusOfCause, ownerId: Long): Int =
        jdbcTemplate.update(
            "UPDATE cause SET statusValue = ? WHERE id = ? AND rcaCaseId IN (SELECT id FROM rcacase WHERE ownerId = ?)",
            status.value,
            causeId,
            ownerId,
        )

    fun updateCorrectionStatus(correctionId: Long, status: StatusOfCorrection, ownerId: Long): Int =
        jdbcTemplate.update(
            """
                UPDATE correction SET statusValue = ?
                WHERE id = ? AND causeId IN (
                    SELECT c.id FROM cause c JOIN rcacase r ON r.id = c.rcaCaseId WHERE r.ownerId = ?
                )
            """.trimIndent(),
            status.value,
            correctionId,
            ownerId,
        )

    private companion object {
        const val NO_USER = -1L
    }
}
