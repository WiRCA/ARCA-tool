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

package org.wirca.arca.rca

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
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
                caseGoals,
                companyProducts,
                description,
                created,
                updated
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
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
            ps.setString(11, rcaCase.caseGoals ?: "")
            ps.setString(12, rcaCase.companyProducts)
            ps.setString(13, rcaCase.description)
            ps.setObject(14, rcaCase.created)
            ps.setObject(15, rcaCase.updated)
            ps
        }, keyHolder)

        val generatedId = keyHolder.key?.toLong()
        if (generatedId != null) {
            rcaCase.id = generatedId
        }
        return rcaCase
    }

    fun update(rcaCase: RcaCase): RcaCase {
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
            rcaCase.caseGoals ?: "",
            rcaCase.companyProducts,
            rcaCase.description,
            rcaCase.created,
            rcaCase.updated,
            rcaCase.id,
        )
        return rcaCase
    }

    fun findAll(): List<RcaCase> =
        jdbcTemplate.query(
            """
                SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue,
                       companySizeValue, isMultinational, isCasePublic, caseGoals, companyProducts,
                       description, created, updated
                FROM rcacase
                ORDER BY id DESC
            """.trimIndent()
        ) { rs: ResultSet, _: Int ->
            mapRow(rs)
        }

    fun findById(id: Long): RcaCase? =
        jdbcTemplate.query(
            """
                SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue,
                       companySizeValue, isMultinational, isCasePublic, caseGoals, companyProducts,
                       description, created, updated
                FROM rcacase WHERE id = ?
            """.trimIndent(),
            arrayOf(id),
            intArrayOf(Types.BIGINT)
        ) { rs: ResultSet, _: Int -> mapRow(rs) }.firstOrNull()

    fun getRcaCase(urlHash: String): RcaCase? =
        jdbcTemplate.query(
            "SELECT id, URLHash, importId, problemId, ownerId, name, companyName, caseTypeValue, companySizeValue, isMultinational, isCasePublic, caseGoals, companyProducts, description, created, updated FROM rcacase WHERE URLHash = ?",
            arrayOf(urlHash),
            intArrayOf(Types.VARCHAR)
        ) { rs: ResultSet, _: Int -> mapRow(rs) }.firstOrNull()

    fun getClassificationsByCaseId(rcaCaseId: Long): List<Classification> =
        jdbcTemplate.query(
            "SELECT id, name, explanation, abbreviation, rcaCaseId, creatorId, updated, classificationDimension, cause_id FROM classification WHERE rcaCaseId=?",
            arrayOf(rcaCaseId),
            intArrayOf(Types.BIGINT)
        ) { rs: ResultSet, _: Int ->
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
        }

    fun getClassificationsByCaseId(rcaCaseId: Long, classificationDimension: Int): List<Classification> =
        jdbcTemplate.query(
            "SELECT id, name, explanation, abbreviation, rcaCaseId, creatorId, updated, classificationDimension, cause_id FROM classification WHERE rcaCaseId=? AND classificationDimension=?",
            arrayOf<Any>(rcaCaseId, classificationDimension),
            intArrayOf(Types.BIGINT, Types.INTEGER)
        ) { rs: ResultSet, _: Int ->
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
        }

    private fun mapRow(rs: ResultSet): RcaCase =
        RcaCase(
            id = rs.getNullableLong("id"),
            caseName = rs.getString("name") ?: "",
            URLHash = rs.getString("URLHash") ?: "",
            importId = rs.getNullableLong("importId"),
            caseTypeValue = RcaCaseType.entries.firstOrNull { it.value == rs.getInt("caseTypeValue") } ?: RcaCaseType.OTHER,
            caseGoals = rs.getString("caseGoals"),
            companySizeValue = CompanySize.entries.firstOrNull { it.value == rs.getInt("companySizeValue") } ?: CompanySize.MORE,
            description = rs.getString("description") ?: "",
            isMultinational = rs.getBoolean("isMultinational"),
            companyName = rs.getString("companyName") ?: "",
            companyProducts = rs.getString("companyProducts") ?: "",
            isCasePublic = rs.getBoolean("isCasePublic"),
            ownerId = rs.getLong("ownerId"),
            problem = rs.getNullableLong("problemId")?.let { Cause(id = it) },
            causes = linkedSetOf(),
            created = rs.getTimestamp("created")?.toLocalDateTime() ?: LocalDateTime.now(),
            updated = rs.getTimestamp("updated")?.toLocalDateTime() ?: LocalDateTime.now(),
        )
}
