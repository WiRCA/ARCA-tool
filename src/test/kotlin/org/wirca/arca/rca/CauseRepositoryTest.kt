package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource

class CauseRepositoryTest {
    private lateinit var jdbcTemplate: JdbcTemplate
    private lateinit var repository: CauseRepository

    @BeforeEach
    fun setUp() {
        val dataSource = DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:cause-repository-${System.nanoTime()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
            username = "sa"
            password = ""
        }
        jdbcTemplate = JdbcTemplate(dataSource)
        jdbcTemplate.execute(
            "CREATE TABLE rcacase (id BIGINT PRIMARY KEY, ownerId BIGINT NOT NULL, isCasePublic BOOLEAN NOT NULL, problemId BIGINT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE cause (id BIGINT PRIMARY KEY, name VARCHAR(255), creatorId BIGINT NOT NULL, rcaCaseId BIGINT NOT NULL)",
        )
        jdbcTemplate.update("INSERT INTO rcacase (id, ownerId, isCasePublic, problemId) VALUES (3, 10, FALSE, 1)")
        jdbcTemplate.update("INSERT INTO cause (id, name, creatorId, rcaCaseId) VALUES (1, 'Root', 10, 3)")
        jdbcTemplate.update("INSERT INTO cause (id, name, creatorId, rcaCaseId) VALUES (2, 'Cause', 7, 3)")
        repository = CauseRepository(jdbcTemplate)
    }

    @Test
    fun `cause access lookup identifies root and case access metadata`() {
        assertEquals(CauseAccess(3L, 10L, false, 10L, true), repository.findAccess(1L))
        assertEquals(CauseAccess(3L, 10L, false, 7L, false), repository.findAccess(2L))
        assertEquals(null, repository.findAccess(999L))
    }

    @Test
    fun `rename only applies to non-root causes by owner or creator`() {
        assertEquals(0, repository.rename(1L, "Renamed root", 10L))
        assertEquals(0, repository.rename(2L, "Unauthorized", 8L))
        assertEquals(1, repository.rename(2L, "Renamed by creator", 7L))
        assertEquals("Renamed by creator", jdbcTemplate.queryForObject("SELECT name FROM cause WHERE id = 2", String::class.java))
        assertEquals(1, repository.rename(2L, "Renamed by owner", 10L))
    }
}
