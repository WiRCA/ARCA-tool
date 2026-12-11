package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.time.LocalDateTime
import java.util.UUID

class RcaCaseRepositoryTest {

    @Test
    fun `save assigns generated id and preserves nullable references and legacy enum values`() {
        val jdbcTemplate = testJdbcTemplate()
        val repository = RcaCaseRepository(jdbcTemplate)
        val created = LocalDateTime.of(2026, 9, 19, 17, 10)
        val updated = created.plusMinutes(5)
        val rcaCase = RcaCase(
            caseName = "Initial case",
            URLHash = "initial-hash",
            importId = null,
            caseTypeValue = RcaCaseType.HR,
            companySizeValue = CompanySize.HUNDRED,
            caseGoals = "Find the cause",
            description = "Initial description",
            isMultinational = true,
            companyName = "Example Ltd",
            companyProducts = "Software",
            isCasePublic = true,
            ownerId = 42L,
            created = created,
            updated = updated,
        )

        repository.save(rcaCase)

        val loaded = repository.findById(rcaCase.id!!)
        assertEquals(1L, rcaCase.id)
        assertEquals("Initial case", loaded?.caseName)
        assertEquals("initial-hash", loaded?.URLHash)
        assertNull(loaded?.importId)
        assertEquals(RcaCaseType.HR, loaded?.caseTypeValue)
        assertEquals(CompanySize.HUNDRED, loaded?.companySizeValue)
        assertEquals(true, loaded?.isMultinational)
        assertEquals(true, loaded?.isCasePublic)
        assertEquals(42L, loaded?.ownerId)
        assertEquals(created, loaded?.created)
        assertEquals(updated, loaded?.updated)
    }

    @Test
    fun `save supplies the required created timestamp when bypassing JPA callbacks`() {
        val jdbcTemplate = testJdbcTemplate()
        val rcaCase = RcaCase(caseName = "Timestamp case", URLHash = "timestamp-case")

        RcaCaseRepository(jdbcTemplate).save(rcaCase)

        assertNotNull(rcaCase.created)
        assertNotNull(jdbcTemplate.queryForObject(
            "SELECT created FROM rcacase WHERE id = ?",
            java.sql.Timestamp::class.java,
            rcaCase.id,
        ))
    }

    @Test
    fun `find methods map nullable ids and order cases by descending id`() {
        val jdbcTemplate = testJdbcTemplate()
        val repository = RcaCaseRepository(jdbcTemplate)
        insertCase(
            jdbcTemplate,
            id = 1L,
            urlHash = "first-hash",
            name = "First case",
            importId = 100L,
            problemId = 200L,
            caseType = RcaCaseType.SOFT.value,
            companySize = CompanySize.TEN.value,
        )
        insertCase(
            jdbcTemplate,
            id = 2L,
            urlHash = "second-hash",
            name = "Second case",
            importId = null,
            problemId = null,
            caseType = RcaCaseType.OTHER.value,
            companySize = CompanySize.MORE.value,
        )

        val cases = repository.findAll()

        assertEquals(listOf(2L, 1L), cases.map { it.id })
        assertEquals("Second case", repository.getRcaCase("second-hash")?.caseName)
        assertEquals("Second case", repository.findWithoutCauses("second-hash")?.caseName)
        assertEquals(2L, repository.findIdByURLHash("second-hash"))
        assertEquals(100L, repository.findById(1L)?.importId)
        assertEquals(200L, repository.findById(1L)?.problem?.id)
        assertNull(repository.findById(2L)?.importId)
        assertNull(repository.findById(2L)?.problem)
        assertNull(repository.findById(999L))
        assertNull(repository.getRcaCase("missing-hash"))
        assertNull(repository.findWithoutCauses("missing-hash"))
        assertNull(repository.findIdByURLHash("missing-hash"))
    }

    @Test
    fun `update replaces persisted values and preserves the case id`() {
        val jdbcTemplate = testJdbcTemplate()
        val repository = RcaCaseRepository(jdbcTemplate)
        insertCase(
            jdbcTemplate,
            id = 7L,
            urlHash = "before-hash",
            name = "Before",
            importId = null,
            problemId = null,
            caseType = RcaCaseType.SOFT.value,
            companySize = CompanySize.TEN.value,
        )

        val updatedCase = repository.findById(7L)!!.apply {
            caseName = "After"
            URLHash = "after-hash"
            importId = 700L
            problem = Cause(id = 701L)
            caseTypeValue = RcaCaseType.OTHER
            companySizeValue = CompanySize.MORE
            caseGoals = ""
            description = "Updated description"
            isMultinational = true
            companyName = "Updated Ltd"
            companyProducts = "Updated product"
            isCasePublic = true
            ownerId = 99L
            updated = LocalDateTime.of(2026, 9, 19, 17, 20)
        }

        repository.update(updatedCase)

        val loaded = repository.findById(7L)
        assertEquals(7L, loaded?.id)
        assertEquals("After", loaded?.caseName)
        assertEquals("after-hash", loaded?.URLHash)
        assertEquals(700L, loaded?.importId)
        assertEquals(701L, loaded?.problem?.id)
        assertEquals(RcaCaseType.OTHER, loaded?.caseTypeValue)
        assertEquals(CompanySize.MORE, loaded?.companySizeValue)
        assertEquals("", loaded?.caseGoals)
        assertEquals("Updated description", loaded?.description)
        assertEquals(true, loaded?.isMultinational)
        assertEquals(true, loaded?.isCasePublic)
        assertEquals(99L, loaded?.ownerId)
    }

    private fun insertCase(
        jdbcTemplate: JdbcTemplate,
        id: Long,
        urlHash: String,
        name: String,
        importId: Long?,
        problemId: Long?,
        caseType: Int,
        companySize: Int,
    ) {
        jdbcTemplate.update(
            """
                INSERT INTO rcacase (
                    id, URLHash, importId, problemId, ownerId, name, companyName,
                    caseTypeValue, companySizeValue, isMultinational, isCasePublic,
                    caseGoals, companyProducts, description, created, updated
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id,
            urlHash,
            importId,
            problemId,
            1L,
            name,
            "Example Ltd",
            caseType,
            companySize,
            false,
            false,
            "Goal",
            "Product",
            "Description",
            LocalDateTime.of(2026, 9, 19, 17, 0),
            LocalDateTime.of(2026, 9, 19, 17, 5),
        )
    }

    private fun testJdbcTemplate(): JdbcTemplate {
        val dataSource = DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:rcacase-${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
            username = "sa"
            password = ""
        }
        val jdbcTemplate = JdbcTemplate(dataSource)
        jdbcTemplate.execute(
            """
                CREATE TABLE rcacase (
                    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
                    URLHash VARCHAR(255),
                    importId BIGINT,
                    problemId BIGINT,
                    ownerId BIGINT NOT NULL,
                    name VARCHAR(255) NOT NULL,
                    companyName VARCHAR(255),
                    caseTypeValue SMALLINT NOT NULL,
                    companySizeValue SMALLINT NOT NULL,
                    isMultinational BOOLEAN NOT NULL,
                    isCasePublic BOOLEAN NOT NULL,
                    anonymousEditing BOOLEAN NOT NULL DEFAULT FALSE,
                    caseGoals TEXT NOT NULL,
                    companyProducts TEXT NOT NULL,
                    description TEXT NOT NULL,
                    created TIMESTAMP NOT NULL,
                    updated TIMESTAMP NOT NULL
                )
            """.trimIndent(),
        )
        jdbcTemplate.execute(
            "CREATE TABLE cause (id BIGINT PRIMARY KEY, name VARCHAR(255), creatorId BIGINT, rcaCaseId BIGINT, updated TIMESTAMP, statusValue SMALLINT, xCoordinate INT, yCoordinate INT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE relation (id BIGINT PRIMARY KEY, causeFrom BIGINT, causeTo BIGINT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE classification (id BIGINT PRIMARY KEY, name VARCHAR(255), explanation VARCHAR(255), abbreviation VARCHAR(255), rcaCaseId BIGINT, creatorId BIGINT, updated TIMESTAMP, classificationDimension INT, cause_id BIGINT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE classificationpair (id BIGINT PRIMARY KEY, parent_id BIGINT, child_id BIGINT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE cause_classificationpair (cause_id BIGINT, classifications_id BIGINT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE causelikes (id BIGINT PRIMARY KEY, causeId BIGINT, userId BIGINT)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE correction (id BIGINT PRIMARY KEY, causeId BIGINT NOT NULL, name VARCHAR(255) NOT NULL, description TEXT NOT NULL, statusValue SMALLINT NOT NULL)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE correctioncomments (id BIGINT PRIMARY KEY, correctionId BIGINT, userId BIGINT, comment TEXT NOT NULL, tag SMALLINT, created TIMESTAMP, updated TIMESTAMP)",
        )
        jdbcTemplate.execute(
            "CREATE TABLE correctionlikes (id BIGINT PRIMARY KEY, correctionId BIGINT, userId BIGINT)",
        )
        return jdbcTemplate
    }
}
