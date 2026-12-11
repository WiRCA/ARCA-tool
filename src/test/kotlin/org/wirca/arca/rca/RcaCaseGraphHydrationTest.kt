package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.time.LocalDateTime
import java.util.UUID

class RcaCaseGraphHydrationTest {

    @Test
    fun `loading a case hydrates causes relations classifications and likes`() {
        val jdbc = jdbcTemplate()
        val repository = RcaCaseRepository(jdbc)

        insertCase(jdbc)
        insertCause(jdbc, 10L, "Root")
        insertCause(jdbc, 11L, "Child")
        insertClassification(jdbc, 100L, "What", 1)
        insertClassification(jdbc, 101L, "Where", 2)
        jdbc.update("INSERT INTO relation (id, causeFrom, causeTo) VALUES (5, 11, 10)")
        jdbc.update("INSERT INTO classificationpair (id, parent_id, child_id) VALUES (20, 100, 101)")
        jdbc.update("INSERT INTO cause_classificationpair (cause_id, classifications_id) VALUES (11, 20)")
        jdbc.update("INSERT INTO causelikes (id, causeId, userId) VALUES (1, 11, 42)")

        val loaded = repository.getRcaCase("graph")!!

        assertEquals(2, loaded.causes.size)
        val root = loaded.causes.single { it.id == 10L }
        val child = loaded.causes.single { it.id == 11L }
        assertEquals(root, loaded.problem)
        assertEquals(listOf(child), root.getCauses().toList())
        assertEquals(listOf(root), child.getParents()?.toList())
        assertEquals(listOf(42L), child.likes)
        assertEquals(listOf(20L), child.classifications.map { it.id })
        assertTrue(child.classifications.single().parent.id == 100L)
    }

    private fun insertCase(jdbc: JdbcTemplate) {
        jdbc.update(
            """
                INSERT INTO rcacase (
                    id, URLHash, problemId, ownerId, name, companyName, caseTypeValue,
                    companySizeValue, isMultinational, isCasePublic, caseGoals,
                    companyProducts, description, created, updated
                ) VALUES (1, 'graph', 10, 1, 'Graph', 'Example', 1, 1, false, true,
                    'Goal', 'Product', 'Description', ?, ?)
            """.trimIndent(),
            LocalDateTime.of(2026, 9, 19, 17, 0),
            LocalDateTime.of(2026, 9, 19, 17, 0),
        )
    }

    private fun insertCause(jdbc: JdbcTemplate, id: Long, name: String) {
        jdbc.update(
            """
                INSERT INTO cause (id, name, creatorId, rcaCaseId, updated, statusValue, xCoordinate, yCoordinate)
                VALUES (?, ?, 1, 1, ?, 1, 100, 100)
            """.trimIndent(),
            id,
            name,
            LocalDateTime.of(2026, 9, 19, 17, 0),
        )
    }

    private fun insertClassification(jdbc: JdbcTemplate, id: Long, name: String, dimension: Int) {
        jdbc.update(
            """
                INSERT INTO classification
                    (id, name, explanation, abbreviation, rcaCaseId, creatorId, updated, classificationDimension)
                VALUES (?, ?, '', ?, 1, 1, ?, ?)
            """.trimIndent(),
            id,
            name,
            name.take(2).uppercase(),
            LocalDateTime.of(2026, 9, 19, 17, 0),
            dimension,
        )
    }

    private fun jdbcTemplate(): JdbcTemplate {
        val dataSource = DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:graph-${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
            username = "sa"
            password = ""
        }
        val jdbc = JdbcTemplate(dataSource)
        jdbc.execute("CREATE TABLE rcacase (id BIGINT PRIMARY KEY, URLHash VARCHAR(255), importId BIGINT, problemId BIGINT, ownerId BIGINT, name VARCHAR(255), companyName VARCHAR(255), caseTypeValue SMALLINT, companySizeValue SMALLINT, isMultinational BOOLEAN, isCasePublic BOOLEAN, anonymousEditing BOOLEAN NOT NULL DEFAULT FALSE, caseGoals TEXT NOT NULL, companyProducts TEXT NOT NULL, description TEXT NOT NULL, created TIMESTAMP NOT NULL, updated TIMESTAMP NOT NULL)")
        jdbc.execute("CREATE TABLE cause (id BIGINT PRIMARY KEY, name VARCHAR(255), creatorId BIGINT, rcaCaseId BIGINT, updated TIMESTAMP, statusValue SMALLINT, xCoordinate INT, yCoordinate INT)")
        jdbc.execute("CREATE TABLE relation (id BIGINT PRIMARY KEY, causeFrom BIGINT, causeTo BIGINT)")
        jdbc.execute("CREATE TABLE classification (id BIGINT PRIMARY KEY, name VARCHAR(255), explanation VARCHAR(255), abbreviation VARCHAR(255), rcaCaseId BIGINT, creatorId BIGINT, updated TIMESTAMP, classificationDimension INT, cause_id BIGINT)")
        jdbc.execute("CREATE TABLE classificationpair (id BIGINT PRIMARY KEY, parent_id BIGINT, child_id BIGINT)")
        jdbc.execute("CREATE TABLE cause_classificationpair (cause_id BIGINT, classifications_id BIGINT)")
        jdbc.execute("CREATE TABLE causelikes (id BIGINT PRIMARY KEY, causeId BIGINT, userId BIGINT)")
        jdbc.execute("CREATE TABLE correction (id BIGINT PRIMARY KEY, causeId BIGINT NOT NULL, name VARCHAR(255) NOT NULL, description TEXT NOT NULL, statusValue SMALLINT NOT NULL)")
        jdbc.execute("CREATE TABLE correctioncomments (id BIGINT PRIMARY KEY, correctionId BIGINT, userId BIGINT, comment TEXT NOT NULL, tag SMALLINT, created TIMESTAMP, updated TIMESTAMP)")
        jdbc.execute("CREATE TABLE correctionlikes (id BIGINT PRIMARY KEY, correctionId BIGINT, userId BIGINT)")
        return jdbc
    }
}
