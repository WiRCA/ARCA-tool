package org.wirca.arca

import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.rcacase.CompanySize
import org.wirca.arca.rcacase.RcaCaseType
import java.util.UUID
import org.flywaydb.core.Flyway
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource

/**
 * An empty H2 database with the real schema of the case database, created by its Flyway migrations, and helpers for
 * adding rows that satisfy its constraints.
 *
 * The migrations create ids from sequences that start at 1 and grow by 50. Rows added with an explicit id therefore
 * use ids from 1000 upwards, so that they never collide with the ids that the repositories generate.
 */
class MainDatabase {
    val jdbc: JdbcTemplate

    init {
        val dataSource = DriverManagerDataSource(
            "jdbc:h2:mem:maindb-${UUID.randomUUID()};MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;" +
                "CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
            "sa",
            "",
        )
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration/maindb").load().migrate()
        jdbc = JdbcTemplate(dataSource)
    }

    fun case(id: Long, ownerId: Long = 10L, isPublic: Boolean = false, name: String = "Case $id"): Long {
        jdbc.update(
            """
                INSERT INTO rcacase (id, URLHash, ownerId, name, caseTypeValue, companySizeValue, isCasePublic)
                VALUES (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            id, "case-$id", ownerId, name, RcaCaseType.OTHER.value, CompanySize.MORE.value, isPublic,
        )
        return id
    }

    fun cause(
        id: Long,
        caseId: Long,
        name: String = "Cause $id",
        creatorId: Long? = 10L,
        status: Int = StatusOfCause.DETECTED.value,
    ): Long {
        jdbc.update(
            "INSERT INTO cause (id, name, creatorId, rcaCaseId, statusValue) VALUES (?, ?, ?, ?, ?)",
            id, name, creatorId, caseId, status,
        )
        return id
    }

    /** Makes the cause the root problem of its case. The cause has to exist first. */
    fun root(caseId: Long, causeId: Long) {
        jdbc.update("UPDATE rcacase SET problemId = ? WHERE id = ?", causeId, caseId)
    }

    /** The child is the cause of the parent. */
    fun relation(child: Long, parent: Long) {
        jdbc.update("INSERT INTO relation (causeFrom, causeTo) VALUES (?, ?)", child, parent)
    }

    fun correction(id: Long, causeId: Long, name: String = "Fix $id", description: String = "", status: Int = 1): Long {
        jdbc.update(
            "INSERT INTO correction (id, causeId, name, description, statusValue) VALUES (?, ?, ?, ?, ?)",
            id, causeId, name, description, status,
        )
        return id
    }

    fun classification(id: Long, caseId: Long, name: String, dimension: Int, causeId: Long? = null): Long {
        jdbc.update(
            """
                INSERT INTO classification (id, name, explanation, abbreviation, rcaCaseId, creatorId,
                                            classificationDimension, cause_id)
                VALUES (?, ?, '', ?, ?, 10, ?, ?)
            """.trimIndent(),
            id, name, name.take(2).uppercase(), caseId, dimension, causeId,
        )
        return id
    }

    fun pair(id: Long, parentId: Long, childId: Long): Long {
        jdbc.update("INSERT INTO classificationpair (id, parent_id, child_id) VALUES (?, ?, ?)", id, parentId, childId)
        return id
    }

    fun classify(causeId: Long, pairId: Long) {
        jdbc.update("INSERT INTO cause_classificationpair (cause_id, classifications_id) VALUES (?, ?)", causeId, pairId)
    }

    fun <T : Any> value(sql: String, type: Class<T>, vararg args: Any): T? = jdbc.queryForObject(sql, type, *args)

    fun count(table: String): Int = value("SELECT COUNT(*) FROM $table", Int::class.java)!!
}
