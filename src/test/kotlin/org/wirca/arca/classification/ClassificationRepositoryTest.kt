package org.wirca.arca.classification

import org.wirca.arca.MainDatabase
import java.sql.Timestamp
import java.time.LocalDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.dao.DataIntegrityViolationException

class ClassificationRepositoryTest {
    private val db = MainDatabase()
    private val repository = ClassificationRepository(db.jdbc)

    @Test
    fun `classification repository maps a classification and its references`() {
        db.case(1020L)
        db.cause(1040L, 1020L)
        val updated = LocalDateTime.of(2026, 1, 2, 3, 4, 5)
        db.jdbc.update(
            """
                INSERT INTO classification
                    (id, name, explanation, abbreviation, rcaCaseId, creatorId, updated, classificationDimension, cause_id)
                VALUES (1010, 'Human error', 'Operator action', 'HE', 1020, 30, ?, 1, 1040)
            """.trimIndent(),
            Timestamp.valueOf(updated),
        )

        val classification = repository.findById(1010L)

        assertNotNull(classification)
        assertEquals("Human error", classification?.name)
        assertEquals(1020L, classification?.rcaCase?.id)
        assertEquals(30L, classification?.creatorId)
        assertEquals(1, classification?.classificationDimension)
        assertEquals(1040L, classification?.cause?.id)
        assertEquals(updated, classification?.updated)
        assertNull(repository.findById(999L))
    }

    @Test
    fun `dimension repository reads the dimensions that the schema creates`() {
        val dimensions = ClassificationDimensionRepository(db.jdbc)

        assertEquals(
            listOf(ClassificationDimensionId.CAUSE_CLASS, ClassificationDimensionId.PROCESS_AREA),
            dimensions.getClassificationDimensions().map { it.dimensionId },
        )
        assertEquals("Where", dimensions.valueOf(2)?.name)
        assertNull(dimensions.valueOf(3))
    }

    @Test
    fun `pair repository reuses existing pairs and creates missing pairs`() {
        db.case(1L)
        db.classification(1001L, 1L, "Parent", 1)
        db.classification(1002L, 1L, "Child", 1)
        val pairs = ClassificationPairRepository(db.jdbc, repository)

        val created = pairs.createFromIds(1001L, 1002L)
        val reused = pairs.createFromIds(1001L, 1002L)

        assertNotNull(created.id)
        assertEquals(created.id, reused.id)
        assertEquals(1001L, reused.parent.id)
        assertEquals(1002L, reused.child.id)
    }

    @Test
    fun `classification writes create update and delete only inside the given case`() {
        db.case(1L, ownerId = 7L)
        db.case(2L, ownerId = 8L)

        val id = repository.create(1L, 7L, 2, "Location", "LOC", "Where it happened")

        assertNotNull(id)
        assertEquals("Location", db.value("SELECT name FROM classification WHERE id = ?", String::class.java, id!!))
        assertEquals(7L, db.value("SELECT creatorId FROM classification WHERE id = ?", Long::class.java, id))
        assertEquals(2, db.value("SELECT classificationDimension FROM classification WHERE id = ?", Int::class.java, id))
        assertEquals(1, repository.update(1L, id, 1, "Process", "PROC", "What happened"))
        assertEquals("Process", db.value("SELECT name FROM classification WHERE id = ?", String::class.java, id))
        assertEquals(0, repository.update(2L, id, 2, "Wrong case", "", ""))
        assertEquals(0, repository.delete(2L, id))
        assertEquals(1, repository.delete(1L, id))
        assertEquals(null, repository.create(999L, 7L, 1, "Invalid", "", ""))
    }

    @Test
    fun `classification delete surfaces the in-use constraint`() {
        db.case(1L, ownerId = 7L)
        db.classification(1010L, 1L, "Used", 1)
        db.classify(db.cause(1012L, 1L), db.pair(1011L, 1010L, 1010L))

        assertThrows<DataIntegrityViolationException> { repository.delete(1L, 1010L) }
    }

    @Test
    fun `a classification can be deleted when causes no longer use it`() {
        db.case(1L, ownerId = 7L)
        db.case(2L, ownerId = 7L)
        val cause = db.cause(1012L, 1L)
        db.classification(1010L, 1L, "Area", 2)
        db.classification(1011L, 1L, "Class", 1)
        val pairs = ClassificationPairRepository(db.jdbc, repository)
        pairs.replaceForCause(cause, listOf(1010L to 1011L))
        pairs.replaceForCause(cause, emptyList())

        assertEquals(0, repository.delete(2L, 1010L))
        assertEquals(1, db.count("classificationpair"))
        assertEquals(1, repository.delete(1L, 1010L))
        assertEquals(1, repository.delete(1L, 1011L))
    }

    @Test
    fun `changing classifications updates the modification time of the case`() {
        db.case(1L, ownerId = 7L)
        fun touched(change: () -> Unit): Boolean {
            db.jdbc.update("UPDATE rcacase SET updated = TIMESTAMP '2020-01-01 00:00:00'")
            change()
            return db.value("SELECT updated FROM rcacase WHERE id = 1", LocalDateTime::class.java)!!.year > 2020
        }
        var id = 0L

        assertEquals(true, touched { id = repository.create(1L, 7L, 2, "Location", "LOC", "")!! })
        assertEquals(true, touched { repository.update(1L, id, 2, "Place", "PL", "") })
        assertEquals(false, touched { repository.update(2L, id, 2, "Wrong case", "", "") })
        assertEquals(true, touched { repository.delete(1L, id) })
    }
}
