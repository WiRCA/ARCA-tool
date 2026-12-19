package org.wirca.arca.rcacase

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.wirca.arca.MainDatabase
import org.wirca.arca.cause.Cause
import java.time.LocalDateTime

class RcaCaseRepositoryTest {
    private val db = MainDatabase()
    private val repository = RcaCaseRepository(db.jdbc)

    @Test
    fun `save assigns generated id and preserves nullable references and legacy enum values`() {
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
            anonymousEditing = true,
            ownerId = 42L,
            created = created,
            updated = updated,
        )

        repository.save(rcaCase)

        assertNotNull(rcaCase.id)
        val loaded = repository.findById(rcaCase.id!!)
        assertEquals("Initial case", loaded?.caseName)
        assertEquals("initial-hash", loaded?.URLHash)
        assertNull(loaded?.importId)
        assertEquals(RcaCaseType.HR, loaded?.caseTypeValue)
        assertEquals(CompanySize.HUNDRED, loaded?.companySizeValue)
        assertEquals(true, loaded?.isMultinational)
        assertEquals(true, loaded?.isCasePublic)
        assertEquals(true, loaded?.anonymousEditing)
        assertEquals(42L, loaded?.ownerId)
        assertEquals(created, loaded?.created)
        assertEquals(updated, loaded?.updated)
    }

    @Test
    fun `save supplies the required created timestamp when bypassing JPA callbacks`() {
        val rcaCase = RcaCase(caseName = "Timestamp case", URLHash = "timestamp-case")

        repository.save(rcaCase)

        assertNotNull(rcaCase.created)
        assertNotNull(db.value("SELECT created FROM rcacase WHERE id = ?", java.sql.Timestamp::class.java, rcaCase.id!!))
    }

    @Test
    fun `find methods map nullable ids and order cases by descending id`() {
        insertCase(id = 1001L, urlHash = "first-hash", name = "First case", importId = 100L, caseType = RcaCaseType.SOFT)
        db.root(1001L, db.cause(1200L, 1001L, "Problem"))
        insertCase(id = 1002L, urlHash = "second-hash", name = "Second case", importId = null, caseType = RcaCaseType.OTHER)

        val cases = repository.findAll()

        assertEquals(listOf(1002L, 1001L), cases.map { it.id })
        assertEquals("Second case", repository.getRcaCase("second-hash")?.caseName)
        assertEquals("Second case", repository.findWithoutCauses("second-hash")?.caseName)
        assertEquals(1002L, repository.findIdByURLHash("second-hash"))
        assertEquals(100L, repository.findById(1001L)?.importId)
        assertEquals(1200L, repository.findById(1001L)?.problem?.id)
        assertEquals(RcaCaseType.SOFT, repository.findById(1001L)?.caseTypeValue)
        assertNull(repository.findById(1002L)?.importId)
        assertNull(repository.findById(1002L)?.problem)
        assertNull(repository.findById(999L))
        assertNull(repository.getRcaCase("missing-hash"))
        assertNull(repository.findWithoutCauses("missing-hash"))
        assertNull(repository.findIdByURLHash("missing-hash"))
    }

    @Test
    fun `update replaces persisted values and preserves the case id`() {
        insertCase(id = 1007L, urlHash = "before-hash", name = "Before", importId = null, caseType = RcaCaseType.SOFT)
        db.cause(1701L, 1007L, "New problem")

        val updatedCase = repository.findById(1007L)!!.apply {
            caseName = "After"
            URLHash = "after-hash"
            importId = 700L
            problem = Cause(id = 1701L)
            caseTypeValue = RcaCaseType.OTHER
            companySizeValue = CompanySize.MORE
            caseGoals = ""
            description = "Updated description"
            isMultinational = true
            companyName = "Updated Ltd"
            companyProducts = "Updated product"
            isCasePublic = true
            anonymousEditing = true
            ownerId = 99L
            updated = LocalDateTime.of(2026, 9, 19, 17, 20)
        }

        repository.update(updatedCase)

        val loaded = repository.findById(1007L)
        assertEquals(1007L, loaded?.id)
        assertEquals("After", loaded?.caseName)
        assertEquals("after-hash", loaded?.URLHash)
        assertEquals(700L, loaded?.importId)
        assertEquals(1701L, loaded?.problem?.id)
        assertEquals(RcaCaseType.OTHER, loaded?.caseTypeValue)
        assertEquals(CompanySize.MORE, loaded?.companySizeValue)
        assertEquals("", loaded?.caseGoals)
        assertEquals("Updated description", loaded?.description)
        assertEquals(true, loaded?.isMultinational)
        assertEquals(true, loaded?.isCasePublic)
        assertEquals(true, loaded?.anonymousEditing)
        assertEquals(99L, loaded?.ownerId)
    }

    @Test
    fun `saving the details changes the visibility only when asked to`() {
        db.case(1008L, isPublic = true)
        val asLoaded = repository.findWithoutCauses(1008L)!!.apply { caseName = "Edited by a member" }
        db.jdbc.update("UPDATE rcacase SET isCasePublic = FALSE WHERE id = 1008")

        repository.updateDetails(asLoaded, withVisibility = false)
        val afterMember = repository.findWithoutCauses(1008L)!!
        assertEquals("Edited by a member", afterMember.caseName)
        assertEquals(false, afterMember.isCasePublic)

        repository.updateDetails(asLoaded.apply { anonymousEditing = true }, withVisibility = true)
        val afterOwner = repository.findWithoutCauses(1008L)!!
        assertEquals(true, afterOwner.isCasePublic)
        assertEquals(true, afterOwner.anonymousEditing)
    }

    private fun insertCase(id: Long, urlHash: String, name: String, importId: Long?, caseType: RcaCaseType) {
        db.jdbc.update(
            """
                INSERT INTO rcacase (
                    id, URLHash, importId, ownerId, name, companyName, caseTypeValue, companySizeValue,
                    caseGoals, companyProducts, description, created, updated
                ) VALUES (?, ?, ?, 1, ?, 'Example Ltd', ?, ?, 'Goal', 'Product', 'Description', ?, ?)
            """.trimIndent(),
            id,
            urlHash,
            importId,
            name,
            caseType.value,
            CompanySize.TEN.value,
            LocalDateTime.of(2026, 9, 19, 17, 0),
            LocalDateTime.of(2026, 9, 19, 17, 5),
        )
    }
}
