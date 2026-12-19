package org.wirca.arca.cause

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wirca.arca.MainDatabase

class CauseRepositoryTest {
    private val db = MainDatabase()
    private val repository = CauseRepository(db.jdbc)
    private val case = db.case(3L, ownerId = 10L)
    private val root = db.cause(1001L, case, "Root", creatorId = 10L).also { db.root(case, it) }
    private val cause = db.cause(1002L, case, "Cause", creatorId = 7L)

    private fun int(sql: String, vararg args: Any) = db.value(sql, Int::class.java, *args)

    @Test
    fun `cause access lookup identifies root and case access metadata`() {
        assertEquals(CauseAccess(case, 10L, false, 10L, true), repository.findAccess(root))
        assertEquals(CauseAccess(case, 10L, false, 7L, false), repository.findAccess(cause))
        assertEquals(null, repository.findAccess(999L))
    }

    @Test
    fun `rename only applies to non-root causes by owner or creator`() {
        assertEquals(0, repository.rename(root, "Renamed root", 10L))
        assertEquals(0, repository.rename(cause, "Unauthorized", 8L))
        assertEquals(1, repository.rename(cause, "Renamed by creator", 7L))
        assertEquals("Renamed by creator", db.value("SELECT name FROM cause WHERE id = ?", String::class.java, cause))
        assertEquals(1, repository.rename(cause, "Renamed by owner", 10L))
    }

    @Test
    fun `root cause creation supplies required legacy columns`() {
        val created = repository.createRoot(case, "New problem", 10L)
        val id = created.id!!

        assertEquals(case, db.value("SELECT rcaCaseId FROM cause WHERE id = ?", Long::class.java, id))
        assertEquals("New problem", db.value("SELECT name FROM cause WHERE id = ?", String::class.java, id))
        assertEquals(10L, db.value("SELECT creatorId FROM cause WHERE id = ?", Long::class.java, id))
        assertEquals(1, int("SELECT statusValue FROM cause WHERE id = ?", id))
        assertEquals(100, int("SELECT xCoordinate FROM cause WHERE id = ?", id))
        assertEquals(100, int("SELECT yCoordinate FROM cause WHERE id = ?", id))
        assertEquals(created.updated, db.value("SELECT updated FROM cause WHERE id = ?", java.time.LocalDateTime::class.java, id))
    }

    @Test
    fun `child creation inserts cause with generated layout coordinates and parent relation`() {
        val firstChild = repository.createChild(root, "First child", 7L)
        val secondChild = repository.createChild(root, "Second child", 7L)

        assertEquals(
            listOf(firstChild, secondChild),
            db.jdbc.queryForList("SELECT causeFrom FROM relation WHERE causeTo = ? ORDER BY id", Long::class.java, root),
        )
        assertEquals(7L, db.value("SELECT creatorId FROM cause WHERE id = ?", Long::class.java, firstChild))
        assertEquals(case, db.value("SELECT rcaCaseId FROM cause WHERE id = ?", Long::class.java, firstChild))
        assertEquals(1, int("SELECT statusValue FROM cause WHERE id = ?", firstChild))
        assertEquals("First child", db.value("SELECT name FROM cause WHERE id = ?", String::class.java, firstChild))
        assertEquals(106, int("SELECT xCoordinate FROM cause WHERE id = ?", firstChild))
        assertEquals(106, int("SELECT yCoordinate FROM cause WHERE id = ?", firstChild))
        assertEquals(0, int("SELECT xCoordinate FROM cause WHERE id = ?", secondChild))
        assertEquals(150, int("SELECT yCoordinate FROM cause WHERE id = ?", secondChild))
    }

    @Test
    fun `child layout coordinates include the persisted parent position`() {
        val child = repository.createChild(cause, "Nested cause", 7L)

        assertEquals(206, int("SELECT xCoordinate FROM cause WHERE id = ?", child))
        assertEquals(206, int("SELECT yCoordinate FROM cause WHERE id = ?", child))
    }

    @Test
    fun `a cause added by an anonymous visitor has no creator`() {
        val child = repository.createChild(root, "Anonymous idea", null)

        assertEquals(null, db.value("SELECT creatorId FROM cause WHERE id = ?", Long::class.java, child))
    }

    @Test
    fun `coordinates are persisted for an existing cause only`() {
        assertEquals(1, repository.updateCoordinates(cause, -25, 80))
        assertEquals(-25, int("SELECT xCoordinate FROM cause WHERE id = ?", cause))
        assertEquals(80, int("SELECT yCoordinate FROM cause WHERE id = ?", cause))
        assertEquals(0, repository.updateCoordinates(999L, 0, 0))
    }

    @Test
    fun `changing causes updates the modification time of the case`() {
        fun touched(change: () -> Unit): Boolean {
            db.jdbc.update("UPDATE rcacase SET updated = TIMESTAMP '2020-01-01 00:00:00'")
            change()
            return db.value("SELECT updated FROM rcacase WHERE id = ?", java.time.LocalDateTime::class.java, case)!!.year > 2020
        }

        assertEquals(true, touched { repository.createChild(root, "Child", 7L) })
        assertEquals(true, touched { repository.rename(cause, "Renamed", 7L) })
        assertEquals(true, touched { repository.updateCoordinates(cause, 1, 2) })
        assertEquals(false, touched { repository.rename(cause, "Unauthorized", 8L) })
    }

    @Test
    fun `cause likes preserve owner duplicates and remove only one like at a time`() {
        assertEquals(1, repository.addLike(cause, 7L))
        assertEquals(0, repository.addLike(cause, 7L))
        assertEquals(1, repository.addLike(cause, 10L, allowDuplicate = true))
        assertEquals(1, repository.addLike(cause, 10L, allowDuplicate = true))
        assertEquals(CauseLikeState(3, true, true), repository.findLikeState(cause, 10L, 10L))
        assertEquals(1, repository.removeLike(cause, 10L))
        assertEquals(CauseLikeState(2, true, true), repository.findLikeState(cause, 10L, 10L))
        assertEquals(0, repository.addLike(999L, 11L))
        assertEquals(null, repository.findLikeState(999L, 11L, 10L))
    }

    @Test
    fun `cause deletion refuses unauthorized and root deletes without side effects`() {
        db.relation(child = cause, parent = root)

        assertEquals(false, repository.deleteCause(cause, 8L))
        assertEquals(false, repository.deleteCause(root, 10L))
        assertEquals(2, db.count("cause"))
        assertEquals(1, db.count("relation"))
    }

    @Test
    fun `cause deletion cleans graph dependents and preserves classifications`() {
        db.relation(child = cause, parent = root)
        db.relation(child = root, parent = cause)
        db.jdbc.update("INSERT INTO causelikes (causeId, userId) VALUES (?, 7)", cause)
        val correction = db.correction(1020L, cause, "Fix", "Action")
        db.jdbc.update("INSERT INTO correctionlikes (correctionId, userId) VALUES (?, 7)", correction)
        db.jdbc.update("INSERT INTO correctioncomments (correctionId, userId, comment) VALUES (?, 7, 'Comment')", correction)
        val area = db.classification(1030L, case, "Testing", 2, causeId = cause)
        val causeClass = db.classification(1031L, case, "Methods", 1)
        db.classify(cause, db.pair(1040L, area, causeClass))

        assertEquals(true, repository.deleteCause(cause, 10L))

        assertEquals(1, db.count("cause"))
        listOf("relation", "causelikes", "correction", "correctionlikes", "correctioncomments", "cause_classificationpair")
            .forEach { table -> assertEquals(0, db.count(table), table) }
        assertEquals(2, db.count("classification"))
        assertEquals(null, db.value("SELECT cause_id FROM classification WHERE id = ?", Long::class.java, area))
    }
}
