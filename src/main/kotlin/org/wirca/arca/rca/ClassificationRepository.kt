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
import org.springframework.stereotype.Repository
import java.sql.ResultSet

@Repository
class ClassificationRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
) {
    fun findById(id: Long): Classification? =
        jdbcTemplate.query(
            """
                SELECT id, name, explanation, abbreviation, rcaCaseId, creatorId,
                       updated, classificationDimension, cause_id
                FROM classification
                WHERE id = ?
            """.trimIndent(),
            arrayOf(id),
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