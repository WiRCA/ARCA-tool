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

package org.wirca.arca.classification

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.query
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import org.wirca.arca.cause.Cause
import org.wirca.arca.rcacase.RcaCase
import java.sql.ResultSet
import java.time.LocalDateTime

@Repository
class ClassificationRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    @Transactional(transactionManager = "mainDbTransactionManager")
    fun create(
        caseId: Long,
        creatorId: Long,
        type: Int,
        name: String,
        abbreviation: String,
        explanation: String,
    ): Long? {
        val keyHolder = GeneratedKeyHolder()
        val inserted = jdbcTemplate.update({ connection ->
            connection.prepareStatement(
                """
                    INSERT INTO classification
                        (rcaCaseId, creatorId, classificationDimension, name, abbreviation, explanation, updated)
                    SELECT ?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP
                    WHERE EXISTS (SELECT 1 FROM rcacase WHERE id = ?)
                """.trimIndent(),
                arrayOf("id"),
            ).apply {
                setLong(1, caseId)
                setLong(2, creatorId)
                setInt(3, type)
                setString(4, name)
                setString(5, abbreviation)
                setString(6, explanation)
                setLong(7, caseId)
            }
        }, keyHolder)
        if (inserted != 1) return null
        touchCase(caseId)
        return keyHolder.key?.toLong()
    }

    /** The case list shows and sorts by the time when the case or something in it was last changed. */
    private fun touchCase(caseId: Long) {
        jdbcTemplate.update("UPDATE rcacase SET updated = ? WHERE id = ?", LocalDateTime.now(), caseId)
    }

    @Transactional(transactionManager = "mainDbTransactionManager")
    fun update(
        caseId: Long,
        classificationId: Long,
        type: Int,
        name: String,
        abbreviation: String,
        explanation: String,
    ): Int {
        val changed = jdbcTemplate.update(
            """
                UPDATE classification
                SET classificationDimension = ?, name = ?, abbreviation = ?, explanation = ?,
                    updated = CURRENT_TIMESTAMP
                WHERE id = ? AND rcaCaseId = ?
            """.trimIndent(),
            type,
            name,
            abbreviation,
            explanation,
            classificationId,
            caseId,
        )
        if (changed > 0) touchCase(caseId)
        return changed
    }

    /**
     * Fails with a constraint violation if a cause still uses the classification. The pairs that causes have used
     * earlier stay in the database, so the unused ones are removed first.
     */
    @Transactional(transactionManager = "mainDbTransactionManager")
    fun delete(caseId: Long, classificationId: Long): Int {
        jdbcTemplate.update(
            """
                DELETE FROM classificationpair
                WHERE (parent_id = ? OR child_id = ?)
                  AND EXISTS (SELECT 1 FROM classification WHERE id = ? AND rcaCaseId = ?)
                  AND NOT EXISTS (
                      SELECT 1 FROM cause_classificationpair WHERE classifications_id = classificationpair.id
                  )
            """.trimIndent(),
            classificationId,
            classificationId,
            classificationId,
            caseId,
        )
        val deleted = jdbcTemplate.update(
            "DELETE FROM classification WHERE id = ? AND rcaCaseId = ?",
            classificationId,
            caseId,
        )
        if (deleted > 0) touchCase(caseId)
        return deleted
    }

    fun findById(id: Long): Classification? =
        jdbcTemplate.query(
            """
                SELECT id, name, explanation, abbreviation, rcaCaseId, creatorId,
                       updated, classificationDimension, cause_id
                FROM classification
                WHERE id = ?
            """.trimIndent(),
            *arrayOf(id),
        ) { rs: ResultSet, _: Int -> mapRow(rs) }.firstOrNull()

    private fun mapRow(rs: ResultSet): Classification =
        Classification(
            id = rs.getLong("id"),
            name = rs.getString("name") ?: "",
            explanation = rs.getString("explanation") ?: "",
            abbreviation = rs.getString("abbreviation") ?: "",
            rcaCase = RcaCase(
                id = rs.getLong("rcaCaseId"),
                caseName = "",
            ),
            creatorId = rs.getLong("creatorId"),
            updated = rs.getTimestamp("updated")?.toLocalDateTime() ?: java.time.LocalDateTime.now(),
            classificationDimension = rs.getInt("classificationDimension"),
            cause = rs.getObject("cause_id")?.let { Cause(id = (it as Number).toLong()) },
        )
}