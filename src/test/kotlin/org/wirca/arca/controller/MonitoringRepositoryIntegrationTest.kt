package org.wirca.arca.controller

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.wirca.arca.rca.StatusOfCause
import org.wirca.arca.rca.StatusOfCorrection

class MonitoringRepositoryIntegrationTest {
    private lateinit var jdbcTemplate: JdbcTemplate
    private lateinit var repository: MonitoringRepository

    @BeforeEach
    fun setUp() {
        val dataSource = DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:monitoring-${System.nanoTime()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
            username = "sa"
            password = ""
        }
        jdbcTemplate = JdbcTemplate(dataSource)
        jdbcTemplate.execute(
            """
                CREATE TABLE rcacase (
                    id BIGINT PRIMARY KEY,
                    name VARCHAR(255) NOT NULL,
                    ownerId BIGINT NOT NULL,
                    isCasePublic BOOLEAN NOT NULL
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute(
            """
                CREATE TABLE cause (
                    id BIGINT PRIMARY KEY,
                    name VARCHAR(255) NOT NULL,
                    rcaCaseId BIGINT NOT NULL,
                    statusValue SMALLINT NOT NULL
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute(
            """
                CREATE TABLE correction (
                    id BIGINT PRIMARY KEY,
                    causeId BIGINT NOT NULL,
                    name VARCHAR(255) NOT NULL,
                    description TEXT NOT NULL,
                    statusValue SMALLINT NOT NULL
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute("CREATE TABLE causelikes (id BIGINT PRIMARY KEY, causeId BIGINT NOT NULL, userId BIGINT NOT NULL)")
        jdbcTemplate.execute("CREATE TABLE correctionlikes (id BIGINT PRIMARY KEY, correctionId BIGINT NOT NULL, userId BIGINT NOT NULL)")

        jdbcTemplate.update("INSERT INTO rcacase (id, name, ownerId, isCasePublic) VALUES (1, 'Public case', 10, TRUE)")
        jdbcTemplate.update("INSERT INTO rcacase (id, name, ownerId, isCasePublic) VALUES (2, 'Private case', 20, FALSE)")
        jdbcTemplate.update("INSERT INTO cause (id, name, rcaCaseId, statusValue) VALUES (11, 'Public cause', 1, 1)")
        jdbcTemplate.update("INSERT INTO cause (id, name, rcaCaseId, statusValue) VALUES (12, 'Private cause', 2, 4)")
        jdbcTemplate.update("INSERT INTO correction (id, causeId, name, description, statusValue) VALUES (21, 11, 'Public fix', 'Fix description', 1)")
        jdbcTemplate.update("INSERT INTO causelikes (id, causeId, userId) VALUES (31, 11, 99)")
        jdbcTemplate.update("INSERT INTO causelikes (id, causeId, userId) VALUES (32, 11, 100)")
        jdbcTemplate.update("INSERT INTO correctionlikes (id, correctionId, userId) VALUES (41, 21, 99)")
        repository = MonitoringRepository(jdbcTemplate)
    }

    @Test
    fun `loads monitoring rows with counts and status filters`() {
        val causes = repository.findCauses(setOf(1L, 2L), listOf(StatusOfCause.DETECTED.value))
        val corrections = repository.findCorrections(setOf(1L), listOf(StatusOfCorrection.IDEA.value))

        assertEquals(listOf(11L), causes.map { it.id })
        assertEquals("Public case", causes.single().caseName)
        assertEquals(2, causes.single().likes)
        assertEquals(1, causes.single().correctionCount)
        assertEquals(listOf(21L), corrections.map { it.id })
        assertEquals(1, corrections.single().likes)
    }

    @Test
    fun `status updates require the case owner`() {
        assertEquals(0, repository.updateCauseStatus(11L, StatusOfCause.FIXED, 999L))
        assertEquals(1, repository.updateCauseStatus(11L, StatusOfCause.FIXED, 10L))
        assertEquals(StatusOfCause.FIXED.value, jdbcTemplate.queryForObject("SELECT statusValue FROM cause WHERE id = 11", Int::class.java))

        assertEquals(0, repository.updateCorrectionStatus(21L, StatusOfCorrection.IMPLEMENTED, 999L))
        assertEquals(1, repository.updateCorrectionStatus(21L, StatusOfCorrection.IMPLEMENTED, 10L))
        assertTrue(
            jdbcTemplate.queryForObject("SELECT statusValue FROM correction WHERE id = 21", Int::class.java) ==
                StatusOfCorrection.IMPLEMENTED.value,
        )
    }
}
