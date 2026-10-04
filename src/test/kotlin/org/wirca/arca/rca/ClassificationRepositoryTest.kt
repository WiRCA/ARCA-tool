package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import org.springframework.dao.DataIntegrityViolationException
import java.sql.Timestamp
import java.time.LocalDateTime

class ClassificationRepositoryTest {

    @Test
    fun `classification repository maps a classification and its references`() {
        val jdbcTemplate = testJdbcTemplate()
        val updated = LocalDateTime.of(2026, 1, 2, 3, 4, 5)
        jdbcTemplate.update(
            """
                INSERT INTO classification
                    (id, name, explanation, abbreviation, rcaCaseId, creatorId,
                     updated, classificationDimension, cause_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            10L,
            "Human error",
            "Operator action",
            "HE",
            20L,
            30L,
            Timestamp.valueOf(updated),
            1,
            40L,
        )

        val classification = ClassificationRepository(jdbcTemplate).findById(10L)

        assertNotNull(classification)
        assertEquals("Human error", classification?.name)
        assertEquals(20L, classification?.rcaCase?.id)
        assertEquals(30L, classification?.creatorId)
        assertEquals(1, classification?.classificationDimension)
        assertEquals(40L, classification?.cause?.id)
        assertEquals(updated, classification?.updated)
        assertNull(ClassificationRepository(jdbcTemplate).findById(999L))
    }

    @Test
    fun `dimension repository reads integer dimension ids as enum values`() {
        val jdbcTemplate = testJdbcTemplate()
        jdbcTemplate.update("INSERT INTO dimension (id, dimensionId, name) VALUES (?, ?, ?)", 1L, 1, "What")
        jdbcTemplate.update("INSERT INTO dimension (id, dimensionId, name) VALUES (?, ?, ?)", 2L, 2, "Where")

        val repository = ClassificationDimensionRepository(jdbcTemplate)

        assertEquals(
            listOf(ClassificationDimensionId.WHAT, ClassificationDimensionId.WHERE),
            repository.getClassificationDimensions().map { it.dimensionId },
        )
        assertEquals("Where", repository.valueOf(2)?.name)
        assertNull(repository.valueOf(3))
    }

    @Test
    fun `pair repository reuses existing pairs and creates missing pairs`() {
        val jdbcTemplate = testJdbcTemplate()
        insertClassification(jdbcTemplate, 1L, "Parent")
        insertClassification(jdbcTemplate, 2L, "Child")
        val classificationRepository = ClassificationRepository(jdbcTemplate)
        val repository = ClassificationPairRepository(jdbcTemplate, classificationRepository)

        val created = repository.createFromIds(1L, 2L)
        val reused = repository.createFromIds(1L, 2L)

        assertNotNull(created.id)
        assertEquals(created.id, reused.id)
        assertEquals(1L, reused.parent.id)
        assertEquals(2L, reused.child.id)
    }

    @Test
    fun `classification writes create update and delete only inside the given case`() {
        val jdbcTemplate = testJdbcTemplate()
        jdbcTemplate.update("INSERT INTO rcacase (id, ownerId) VALUES (1, 7), (2, 8)")
        val repository = ClassificationRepository(jdbcTemplate)

        val id = repository.create(1L, 7L, 2, "Location", "LOC", "Where it happened")

        assertNotNull(id)
        assertEquals("Location", jdbcTemplate.queryForObject("SELECT name FROM classification WHERE id = ?", String::class.java, id))
        assertEquals(7L, jdbcTemplate.queryForObject("SELECT creatorId FROM classification WHERE id = ?", Long::class.java, id))
        assertEquals(2, jdbcTemplate.queryForObject("SELECT classificationDimension FROM classification WHERE id = ?", Int::class.java, id))
        assertEquals(1, repository.update(1L, id!!, 1, "Process", "PROC", "What happened"))
        assertEquals("Process", jdbcTemplate.queryForObject("SELECT name FROM classification WHERE id = ?", String::class.java, id))
        assertEquals(0, repository.update(2L, id, 2, "Wrong case", "", ""))
        assertEquals(0, repository.delete(2L, id))
        assertEquals(1, repository.delete(1L, id))
        assertEquals(null, repository.create(999L, 7L, 1, "Invalid", "", ""))
    }

    @Test
    fun `classification delete surfaces the in-use constraint`() {
        val jdbcTemplate = testJdbcTemplate()
        jdbcTemplate.update("INSERT INTO rcacase (id, ownerId) VALUES (1, 7)")
        jdbcTemplate.update(
            "INSERT INTO classification (id, rcaCaseId, creatorId, classificationDimension, name, updated) VALUES (10, 1, 7, 1, 'Used', CURRENT_TIMESTAMP)",
        )
        jdbcTemplate.update("INSERT INTO classificationpair (parent_id, child_id) VALUES (10, 10)")

        assertThrows<DataIntegrityViolationException> {
            ClassificationRepository(jdbcTemplate).delete(1L, 10L)
        }
    }

    private fun insertClassification(jdbcTemplate: JdbcTemplate, id: Long, name: String) {
        jdbcTemplate.update(
            """
                INSERT INTO classification
                    (id, name, explanation, abbreviation, rcaCaseId, creatorId,
                     updated, classificationDimension)
                VALUES (?, ?, '', ?, 1, 1, CURRENT_TIMESTAMP, 1)
            """.trimIndent(),
            id,
            name,
            name.take(2).uppercase(),
        )
    }

    private fun testJdbcTemplate(): JdbcTemplate {
        val dataSource = DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:classification-${counter++};MODE=MySQL;DB_CLOSE_DELAY=-1"
            username = "sa"
            password = ""
        }
        val jdbcTemplate = JdbcTemplate(dataSource)
        jdbcTemplate.execute(
            """
                CREATE TABLE classification (
                    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    name VARCHAR(255),
                    explanation VARCHAR(255),
                    abbreviation VARCHAR(255),
                    rcaCaseId BIGINT,
                    creatorId BIGINT,
                    updated TIMESTAMP NOT NULL,
                    classificationDimension INT NOT NULL,
                    cause_id BIGINT
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute(
            """
                CREATE TABLE dimension (
                    id BIGINT PRIMARY KEY,
                    dimensionId INT,
                    name VARCHAR(255)
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute(
            """
                CREATE TABLE classificationpair (
                    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    child_id BIGINT REFERENCES classification(id),
                    parent_id BIGINT REFERENCES classification(id)
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute("CREATE TABLE rcacase (id BIGINT PRIMARY KEY, ownerId BIGINT)")
        return jdbcTemplate
    }

    companion object {
        private var counter = 0
    }
}
