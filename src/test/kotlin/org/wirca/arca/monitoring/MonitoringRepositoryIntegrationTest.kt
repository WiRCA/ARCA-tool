package org.wirca.arca.monitoring

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.cause.StatusOfCorrection
import org.wirca.arca.rca.MainDatabase

class MonitoringRepositoryIntegrationTest {
    private val db = MainDatabase()
    private val repository = MonitoringRepository(db.jdbc)

    @BeforeEach
    fun setUp() {
        db.case(1L, ownerId = 10L, isPublic = true, name = "Public case")
        db.case(2L, ownerId = 20L, isPublic = false, name = "Private case")
        db.cause(11L, 1L, "Public cause", status = StatusOfCause.DETECTED.value)
        db.cause(12L, 2L, "Private cause", status = StatusOfCause.FIXED.value)
        db.correction(21L, 11L, "Public fix", "Fix description")
        db.jdbc.update("INSERT INTO causelikes (causeId, userId) VALUES (11, 99), (11, 100)")
        db.jdbc.update("INSERT INTO correctionlikes (correctionId, userId) VALUES (21, 99)")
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
        assertEquals(StatusOfCause.FIXED.value, db.value("SELECT statusValue FROM cause WHERE id = 11", Int::class.java))

        assertEquals(0, repository.updateCorrectionStatus(21L, StatusOfCorrection.IMPLEMENTED, 999L))
        assertEquals(1, repository.updateCorrectionStatus(21L, StatusOfCorrection.IMPLEMENTED, 10L))
        assertTrue(
            db.value("SELECT statusValue FROM correction WHERE id = 21", Int::class.java) ==
                StatusOfCorrection.IMPLEMENTED.value,
        )
    }
}
