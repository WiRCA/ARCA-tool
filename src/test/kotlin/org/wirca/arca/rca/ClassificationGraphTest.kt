package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.time.LocalDateTime
import java.util.UUID

class ClassificationGraphTest {

    @Test
    fun `cause classification set uses the legacy join table and preserves pair membership`() {
        val jdbcTemplate = testJdbcTemplate()
        val classificationRepository = ClassificationRepository(jdbcTemplate)
        val pairRepository = ClassificationPairRepository(jdbcTemplate, classificationRepository)
        insertClassification(jdbcTemplate, 1L, "What parent", 1)
        insertClassification(jdbcTemplate, 2L, "What child", 1)
        insertClassification(jdbcTemplate, 3L, "Where child", 2)
        insertPair(jdbcTemplate, 10L, 1L, 2L)
        insertPair(jdbcTemplate, 11L, 1L, 3L)

        val first = pairRepository.createFromIds(1L, 2L)
        val second = pairRepository.createFromIds(1L, 3L)
        val cause = Cause(id = 20L, name = "Cause")
        cause.replaceClassifications(linkedSetOf(first, second))

        assertEquals(linkedSetOf(first, second), cause.classifications)

        jdbcTemplate.update(
            "INSERT INTO cause_classificationpair (cause_id, classifications_id) VALUES (?, ?)",
            cause.id,
            first.id,
        )
        jdbcTemplate.update(
            "INSERT INTO cause_classificationpair (cause_id, classifications_id) VALUES (?, ?)",
            cause.id,
            second.id,
        )

        assertEquals(listOf(10L, 11L), pairRepository.findByCauseId(cause.id!!).map { it.id })
    }

    @Test
    fun `replace cause classifications validates case ownership before replacing membership`() {
        val jdbcTemplate = testJdbcTemplate()
        val classificationRepository = ClassificationRepository(jdbcTemplate)
        val pairRepository = ClassificationPairRepository(jdbcTemplate, classificationRepository)
        insertClassification(jdbcTemplate, 1L, "Parent", 1)
        insertClassification(jdbcTemplate, 2L, "Child", 1)
        insertClassification(jdbcTemplate, 3L, "Other case", 2)
        jdbcTemplate.update("UPDATE classification SET rcaCaseId = 2 WHERE id = 3")
        jdbcTemplate.update("INSERT INTO cause (id, rcaCaseId) VALUES (20, 1)")
        insertPair(jdbcTemplate, 10L, 1L, 2L)
        jdbcTemplate.update("INSERT INTO cause_classificationpair (cause_id, classifications_id) VALUES (20, 10)")

        assertTrue(pairRepository.replaceForCause(20L, listOf(1L to 2L, 1L to 2L)))
        assertEquals(listOf(10L), pairRepository.findByCauseId(20L).map { it.id })
        assertThrows<IllegalArgumentException> {
            pairRepository.replaceForCause(20L, listOf(1L to 3L))
        }
        assertEquals(listOf(10L), pairRepository.findByCauseId(20L).map { it.id })
        assertTrue(pairRepository.replaceForCause(20L, emptyList()))
        assertEquals(emptyList<Long>(), pairRepository.findByCauseId(20L).map { it.id })
        assertEquals(false, pairRepository.replaceForCause(999L, emptyList()))
    }

    @Test
    fun `RCA case finds causes whose classification pair has the requested parent`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val what = Classification(
            id = 10L,
            name = "What",
            explanation = "",
            abbreviation = "W",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 1,
        )
        val where = Classification(
            id = 11L,
            name = "Where",
            explanation = "",
            abbreviation = "WH",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 2,
        )
        val pair = ClassificationPair(id = 50L, parent = what, child = where)
        val matchingCause = Cause(id = 20L, name = "Matching", rcaCase = rcaCase)
        val otherCause = Cause(id = 21L, name = "Other", rcaCase = rcaCase)
        matchingCause.classifications.add(pair)
        rcaCase.causes.addAll(listOf(matchingCause, otherCause))

        val result = rcaCase.getCauseNamesForClassification(10L)

        assertEquals(listOf(matchingCause), result)
        assertTrue(otherCause !in result)
    }

    @Test
    fun `cause classifications have deterministic pair ordering`() {
        val rcaCase = RcaCase(id = 1L, caseName = "Case")
        val parent = Classification(
            id = 1L,
            name = "Parent",
            explanation = "",
            abbreviation = "P",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 1,
        )
        val child = Classification(
            id = 2L,
            name = "Child",
            explanation = "",
            abbreviation = "C",
            rcaCase = rcaCase,
            creatorId = 1L,
            classificationDimension = 2,
        )
        val first = ClassificationPair(id = 10L, parent = parent, child = child)
        val second = ClassificationPair(id = 5L, parent = parent, child = child)
        val cause = Cause(id = 1L, name = "Cause")

        cause.replaceClassifications(linkedSetOf(first, second))

        assertEquals(listOf(5L, 10L), cause.orderedClassifications().map { it.id })
    }

    private fun insertClassification(jdbcTemplate: JdbcTemplate, id: Long, name: String, dimension: Int) {
        jdbcTemplate.update(
            """
                INSERT INTO classification
                    (id, name, explanation, abbreviation, rcaCaseId, creatorId,
                     updated, classificationDimension)
                VALUES (?, ?, '', ?, 1, 1, ?, ?)
            """.trimIndent(),
            id,
            name,
            name.take(2).uppercase(),
            java.sql.Timestamp.valueOf(LocalDateTime.of(2026, 9, 19, 17, 30)),
            dimension,
        )
    }

    private fun insertPair(jdbcTemplate: JdbcTemplate, id: Long, parentId: Long, childId: Long) {
        jdbcTemplate.update(
            "INSERT INTO classificationpair (id, parent_id, child_id) VALUES (?, ?, ?)",
            id,
            parentId,
            childId,
        )
    }

    private fun testJdbcTemplate(): JdbcTemplate {
        val dataSource = DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:classification-graph-${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
            username = "sa"
            password = ""
        }
        val jdbcTemplate = JdbcTemplate(dataSource)
        jdbcTemplate.execute(
            """
                CREATE TABLE classification (
                    id BIGINT PRIMARY KEY,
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
                CREATE TABLE classificationpair (
                    id BIGINT PRIMARY KEY,
                    parent_id BIGINT,
                    child_id BIGINT
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute(
            """
                CREATE TABLE cause_classificationpair (
                    cause_id BIGINT NOT NULL,
                    classifications_id BIGINT NOT NULL,
                    PRIMARY KEY (cause_id, classifications_id)
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute("CREATE TABLE cause (id BIGINT PRIMARY KEY, rcaCaseId BIGINT NOT NULL)")
        return jdbcTemplate
    }
}
