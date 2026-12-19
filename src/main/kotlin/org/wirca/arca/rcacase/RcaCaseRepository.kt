/*
 *  Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 *  Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 *  Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 *  Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 *  Permission is hereby granted, free of charge, to any person obtaining a copy
 *  of this software and associated documentation files (the "Software"), to deal
 *  in the Software without restriction, including without limitation the rights
 *  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 *  copies of the Software, and to permit persons to whom the Software is
 *  furnished to do so, subject to the following conditions:
 *
 *  The above copyright notice and this permission notice shall be included in
 *  all copies or substantial portions of the Software.
 *
 *  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 *  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 *  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 *  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 *  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 *  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 *  THE SOFTWARE.
 */

package org.wirca.arca.rcacase

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.query
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.Comment
import org.wirca.arca.cause.Correction
import org.wirca.arca.cause.Relation
import org.wirca.arca.classification.Classification
import org.wirca.arca.classification.ClassificationPair
import java.sql.ResultSet
import java.sql.Types
import java.time.LocalDateTime

@Repository
open class RcaCaseRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {

    private fun ResultSet.getNullableLong(columnName: String): Long? {
        val value = getObject(columnName)
        return if (value == null || wasNull()) null else getLong(columnName)
    }

    open fun save(rcaCase: RcaCase): RcaCase {
        val created = rcaCase.created ?: LocalDateTime.now().also { rcaCase.created = it }
        val sql = """
            INSERT INTO rcacase (
                URLHash,
                importId,
                problemId,
                ownerId,
                name,
                companyName,
                caseTypeValue,
                companySizeValue,
                isMultinational,
                isCasePublic,
                anonymousEditing,
                caseGoals,
                companyProducts,
                description,
                created,
                updated
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        """.trimIndent()

        val keyHolder = GeneratedKeyHolder()
        jdbcTemplate.update({ connection ->
            val ps = connection.prepareStatement(sql, arrayOf("id"))
            ps.setString(1, rcaCase.URLHash)
            ps.setObject(2, rcaCase.importId)
            ps.setObject(3, rcaCase.problem?.id)
            ps.setLong(4, rcaCase.ownerId)
            ps.setString(5, rcaCase.caseName)
            ps.setString(6, rcaCase.companyName)
            ps.setInt(7, rcaCase.caseTypeValue.value)
            ps.setInt(8, rcaCase.companySizeValue.value)
            ps.setBoolean(9, rcaCase.isMultinational)
            ps.setBoolean(10, rcaCase.isCasePublic)
            ps.setBoolean(11, rcaCase.anonymousEditing)
            ps.setString(12, rcaCase.caseGoals)
            ps.setString(13, rcaCase.companyProducts)
            ps.setString(14, rcaCase.description)
            ps.setObject(15, created)
            ps.setObject(16, rcaCase.updated)
            ps
        }, keyHolder)

        val generatedId = keyHolder.key?.toLong()
        if (generatedId != null) {
            rcaCase.id = generatedId
        }
        return rcaCase
    }

    fun update(rcaCase: RcaCase): RcaCase {
        val created = rcaCase.created ?: LocalDateTime.now().also { rcaCase.created = it }
        val sql = """
            UPDATE rcacase SET
                URLHash = ?,
                importId = ?,
                problemId = ?,
                ownerId = ?,
                name = ?,
                companyName = ?,
                caseTypeValue = ?,
                companySizeValue = ?,
                isMultinational = ?,
                isCasePublic = ?,
                anonymousEditing = ?,
                caseGoals = ?,
                companyProducts = ?,
                description = ?,
                created = ?,
                updated = ?
            WHERE id = ?
        """.trimIndent()

        jdbcTemplate.update(
            sql,
            rcaCase.URLHash,
            rcaCase.importId,
            rcaCase.problem?.id,
            rcaCase.ownerId,
            rcaCase.caseName,
            rcaCase.companyName,
            rcaCase.caseTypeValue.value,
            rcaCase.companySizeValue.value,
            rcaCase.isMultinational,
            rcaCase.isCasePublic,
            rcaCase.anonymousEditing,
            rcaCase.caseGoals,
            rcaCase.companyProducts,
            rcaCase.description,
            created,
            rcaCase.updated,
            rcaCase.id,
        )
        return rcaCase
    }

    /**
     * Saves the fields of the details form. Who may see and change the case is saved only [withVisibility], so that a
     * member's save cannot undo what the owner has changed meanwhile.
     */
    fun updateDetails(rcaCase: RcaCase, withVisibility: Boolean) {
        val details = listOf<Pair<String, Any>>(
            "name" to rcaCase.caseName,
            "companyName" to rcaCase.companyName,
            "caseTypeValue" to rcaCase.caseTypeValue.value,
            "companySizeValue" to rcaCase.companySizeValue.value,
            "isMultinational" to rcaCase.isMultinational,
            "caseGoals" to rcaCase.caseGoals,
            "companyProducts" to rcaCase.companyProducts,
            "description" to rcaCase.description,
            "updated" to rcaCase.updated,
        )
        val visibility = listOf<Pair<String, Any>>(
            "isCasePublic" to rcaCase.isCasePublic,
            "anonymousEditing" to rcaCase.anonymousEditing,
        )
        val columns = if (withVisibility) details + visibility else details
        jdbcTemplate.update(
            "UPDATE rcacase SET ${columns.joinToString { "${it.first} = ?" }} WHERE id = ?",
            *columns.map { it.second }.toTypedArray(),
            rcaCase.id,
        )
    }

    fun findAll(): List<RcaCase> =
        jdbcTemplate.query(
            """
                SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue,
                       companySizeValue, isMultinational, isCasePublic, anonymousEditing, caseGoals, companyProducts,
                       description, created, updated
                FROM rcacase
                ORDER BY id DESC
            """.trimIndent()
        ) { rs: ResultSet, _: Int ->
            mapRow(rs)
        }

    /** Finds the cases without their causes, ordered by id. */
    fun findAllById(ids: Collection<Long>): List<RcaCase> {
        if (ids.isEmpty()) return emptyList()
        return jdbcTemplate.query(
            """
                SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue,
                       companySizeValue, isMultinational, isCasePublic, anonymousEditing, caseGoals, companyProducts,
                       description, created, updated
                FROM rcacase
                WHERE id IN (${ids.joinToString { "?" }})
                ORDER BY id ASC
            """.trimIndent(),
            { rs: ResultSet, _: Int -> mapRow(rs) },
            *ids.toTypedArray(),
        )
    }

    fun findById(id: Long): RcaCase? =
        jdbcTemplate.query(
            """
                SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue,
                       companySizeValue, isMultinational, isCasePublic, anonymousEditing, caseGoals, companyProducts,
                       description, created, updated
                FROM rcacase WHERE id = ?
            """.trimIndent(),
            arrayOf(id),
            intArrayOf(Types.BIGINT)
        ) { rs: ResultSet, _: Int -> mapRow(rs) }.firstOrNull()?.also(::hydrateGraph)

    fun getRcaCase(urlHash: String): RcaCase? =
        jdbcTemplate.query(
            "SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue, companySizeValue, isMultinational, isCasePublic, anonymousEditing, caseGoals, companyProducts, description, created, updated FROM rcacase WHERE URLHash = ?",
            arrayOf(urlHash),
            intArrayOf(Types.VARCHAR)
        ) { rs: ResultSet, _: Int -> mapRow(rs) }.firstOrNull()?.also(::hydrateGraph)

    /** Finds only the case itself, without its causes. Enough for checking access. */
    fun findWithoutCauses(urlHash: String): RcaCase? =
        jdbcTemplate.query(
            """
                SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue,
                       companySizeValue, isMultinational, isCasePublic, anonymousEditing, caseGoals, companyProducts,
                       description, created, updated
                FROM rcacase WHERE URLHash = ?
            """.trimIndent(),
            { rs: ResultSet, _: Int -> mapRow(rs) },
            urlHash,
        ).firstOrNull()

    /** Finds only the case itself, without its causes. Enough for checking access. */
    fun findWithoutCauses(id: Long): RcaCase? = findAllById(listOf(id)).firstOrNull()

    fun findIdByURLHash(urlHash: String): Long? =
        jdbcTemplate.query(
            "SELECT id FROM rcacase WHERE URLHash = ?",
            arrayOf(urlHash),
            intArrayOf(Types.VARCHAR)
        ) { rs: ResultSet, _: Int -> rs.getLong("id") }.firstOrNull()

    fun getClassificationsByCaseId(rcaCaseId: Long): List<Classification> =
        jdbcTemplate.query(
            "SELECT id, name, explanation, abbreviation, rcaCaseId, creatorId, updated, classificationDimension, cause_id FROM classification WHERE rcaCaseId=?",
            arrayOf(rcaCaseId),
            intArrayOf(Types.BIGINT)
        ) { rs: ResultSet, _: Int ->
            mapClassificationRow(rs)
        }

    fun getClassificationsByCaseId(rcaCaseId: Long, classificationDimension: Int): List<Classification> =
        jdbcTemplate.query(
            "SELECT id, name, explanation, abbreviation, rcaCaseId, creatorId, updated, classificationDimension, cause_id FROM classification WHERE rcaCaseId=? AND classificationDimension=?",
            arrayOf<Any>(rcaCaseId, classificationDimension),
            intArrayOf(Types.BIGINT, Types.INTEGER)
        ) { rs: ResultSet, _: Int ->
            mapClassificationRow(rs)
        }

    private fun hydrateGraph(rcaCase: RcaCase) {
        val caseId = rcaCase.id ?: return
        val causes = jdbcTemplate.query(
            """
                SELECT id, name, creatorId, rcaCaseId, updated, statusValue, xCoordinate, yCoordinate
                FROM cause
                WHERE rcaCaseId = ?
                ORDER BY id ASC
            """.trimIndent(),
            *arrayOf(caseId),
        ) { rs: ResultSet, _: Int ->
            Cause(
                id = rs.getLong("id"),
                name = rs.getString("name") ?: "",
                rcaCase = rcaCase,
                creatorId = rs.getLong("creatorId"),
                updated = rs.getTimestamp("updated")?.toLocalDateTime() ?: LocalDateTime.now(),
                statusValue = rs.getInt("statusValue"),
                xCoordinate = rs.getInt("xCoordinate"),
                yCoordinate = rs.getInt("yCoordinate"),
            )
        }
        val causesById = causes.associateBy { it.id!! }
        rcaCase.causes.addAll(causes)

        if (rcaCase.problem?.id != null) {
            rcaCase.problem = causesById[rcaCase.problem!!.id] ?: rcaCase.problem
        }

        jdbcTemplate.query(
            """
                SELECT id, causeFrom, causeTo
                FROM relation
                WHERE causeFrom IN (SELECT id FROM cause WHERE rcaCaseId = ?)
                   OR causeTo IN (SELECT id FROM cause WHERE rcaCaseId = ?)
                ORDER BY id ASC
            """.trimIndent(),
            *arrayOf(caseId, caseId),
        ) { rs: ResultSet, _: Int ->
            val from = causesById[rs.getLong("causeFrom")]
            val to = causesById[rs.getLong("causeTo")]
            if (from != null && to != null) {
                Relation(id = rs.getLong("id"), causeFrom = from, causeTo = to).also {
                    to.causeRelations.add(it)
                    from.effectRelations.add(it)
                }
            }
            Unit
        }

        jdbcTemplate.query(
            """
                SELECT causeId, userId
                FROM causelikes
                WHERE causeId IN (SELECT id FROM cause WHERE rcaCaseId = ?)
                ORDER BY causeId ASC, id ASC
            """.trimIndent(),
            *arrayOf(caseId),
        ) { rs: ResultSet, _: Int ->
            causesById[rs.getLong("causeId")]?.likes?.add(rs.getLong("userId"))
            Unit
        }

        val correctionsById = jdbcTemplate.query(
            """
                SELECT id, causeId, name, description, statusValue
                FROM correction
                WHERE causeId IN (SELECT id FROM cause WHERE rcaCaseId = ?)
                ORDER BY id ASC
            """.trimIndent(),
            *arrayOf(caseId),
        ) { rs: ResultSet, _: Int ->
            val cause = causesById[rs.getLong("causeId")]
                ?: throw IllegalStateException("Correction references missing cause ${rs.getLong("causeId")}")
            Correction(
                id = rs.getLong("id"),
                name = rs.getString("name") ?: "",
                description = rs.getString("description") ?: "",
                statusValue = rs.getInt("statusValue"),
                cause = cause,
            ).also(cause.corrections::add)
        }.associateBy { it.id!! }

        if (correctionsById.isNotEmpty()) {
            hydrateCorrections(caseId, correctionsById)
        }

        val classifications = getClassificationsByCaseId(caseId).associateBy { it.id!! }
        jdbcTemplate.query(
            """
                SELECT ccp.cause_id, cp.id, cp.parent_id, cp.child_id
                FROM cause_classificationpair ccp
                JOIN classificationpair cp ON cp.id = ccp.classifications_id
                JOIN cause c ON c.id = ccp.cause_id
                WHERE c.rcaCaseId = ?
                ORDER BY ccp.cause_id ASC, cp.id ASC
            """.trimIndent(),
            *arrayOf(caseId),
        ) { rs: ResultSet, _: Int ->
            val parent = classifications[rs.getLong("parent_id")]
            val child = classifications[rs.getLong("child_id")]
            val cause = causesById[rs.getLong("cause_id")]
            if (parent != null && child != null && cause != null) {
                cause.classifications.add(
                    ClassificationPair(
                        id = rs.getLong("id"),
                        parent = parent,
                        child = child,
                    ),
                )
            }
            Unit
        }
    }

    /** Loads the comments and likes of all corrections of the case with one query each. */
    private fun hydrateCorrections(caseId: Long, correctionsById: Map<Long, Correction>) {
        jdbcTemplate.query(
            """
                SELECT m.id, m.correctionId, m.userId, m.comment, m.tag, m.created, m.updated
                FROM correctioncomments m
                JOIN correction x ON x.id = m.correctionId
                JOIN cause c ON c.id = x.causeId
                WHERE c.rcaCaseId = ?
                ORDER BY m.id ASC
            """.trimIndent(),
            *arrayOf(caseId),
        ) { rs: ResultSet, _: Int ->
            correctionsById[rs.getLong("correctionId")]?.let { correction ->
                correction.comments.add(
                    Comment(
                        id = rs.getLong("id"),
                        correction = correction,
                        creatorId = rs.getLong("userId"),
                        comment = rs.getString("comment") ?: "",
                        commentType = rs.getInt("tag"),
                        created = rs.getTimestamp("created")?.toLocalDateTime(),
                        updated = rs.getTimestamp("updated")?.toLocalDateTime(),
                    ),
                )
            }
            Unit
        }
        jdbcTemplate.query(
            """
                SELECT l.correctionId, l.userId
                FROM correctionlikes l
                JOIN correction x ON x.id = l.correctionId
                JOIN cause c ON c.id = x.causeId
                WHERE c.rcaCaseId = ?
                ORDER BY l.id ASC
            """.trimIndent(),
            *arrayOf(caseId),
        ) { rs: ResultSet, _: Int ->
            correctionsById[rs.getLong("correctionId")]?.likes?.add(rs.getLong("userId"))
            Unit
        }
    }

    private fun mapClassificationRow(rs: ResultSet): Classification =
        Classification(
            id = rs.getNullableLong("id"),
            name = rs.getString("name") ?: "",
            explanation = rs.getString("explanation") ?: "",
            abbreviation = rs.getString("abbreviation") ?: "",
            rcaCase = RcaCase(id = rs.getNullableLong("rcaCaseId"), caseName = ""),
            creatorId = rs.getLong("creatorId"),
            updated = rs.getTimestamp("updated")?.toLocalDateTime() ?: LocalDateTime.now(),
            classificationDimension = rs.getInt("classificationDimension"),
            cause = null,
        )

    private fun mapRow(rs: ResultSet): RcaCase =
        RcaCase(
            id = rs.getNullableLong("id"),
            caseName = rs.getString("name") ?: "",
            URLHash = rs.getString("URLHash") ?: "",
            importId = rs.getNullableLong("importId"),
            caseTypeValue = RcaCaseType.entries.firstOrNull { it.value == rs.getInt("caseTypeValue") } ?: RcaCaseType.OTHER,
            caseGoals = rs.getString("caseGoals") ?: "",
            companySizeValue = CompanySize.entries.firstOrNull { it.value == rs.getInt("companySizeValue") } ?: CompanySize.MORE,
            description = rs.getString("description") ?: "",
            isMultinational = rs.getBoolean("isMultinational"),
            companyName = rs.getString("companyName") ?: "",
            companyProducts = rs.getString("companyProducts") ?: "",
            isCasePublic = rs.getBoolean("isCasePublic"),
            anonymousEditing = rs.getBoolean("anonymousEditing"),
            ownerId = rs.getLong("ownerId"),
            problem = rs.getNullableLong("problemId")?.let { Cause(id = it) },
            causes = linkedSetOf(),
            created = rs.getTimestamp("created")?.toLocalDateTime() ?: LocalDateTime.now(),
            updated = rs.getTimestamp("updated")?.toLocalDateTime() ?: LocalDateTime.now(),
        )
}
