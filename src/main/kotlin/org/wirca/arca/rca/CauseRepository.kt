package org.wirca.arca.rca

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository

@Repository
class CauseRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun createRoot(rcaCaseId: Long, name: String, creatorId: Long): Cause {
        val keyHolder = GeneratedKeyHolder()
        jdbcTemplate.update({ connection ->
            connection.prepareStatement(
                """
                    INSERT INTO cause (name, creatorId, rcaCaseId, statusValue, xCoordinate, yCoordinate)
                    VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                arrayOf("id"),
            ).apply {
                setString(1, name)
                setLong(2, creatorId)
                setLong(3, rcaCaseId)
                setInt(4, StatusOfCause.DETECTED.value)
                setInt(5, 100)
                setInt(6, 100)
            }
        }, keyHolder)
        val id = keyHolder.key?.toLong()
            ?: error("Creating root cause returned no generated id for RCA case $rcaCaseId")
        return Cause(id = id, name = name, creatorId = creatorId)
    }
}
