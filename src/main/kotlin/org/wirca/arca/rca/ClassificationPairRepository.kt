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
import org.springframework.jdbc.core.PreparedStatementCreator
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import java.sql.Types
import javax.sql.DataSource

class ClassificationPairRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
    @Qualifier("mainDbDataSource") private val dataSource: DataSource,
    private val classificationRepository: ClassificationRepository,
) {

    /**
     * Finds or creates the pair from parent and child IDs.
     * @param parentId the ID of the parent classification
     * @param childId the ID of the child classification
     * @return a ClassificationPair with the given parent and child IDs
     */
    fun createFromIds(parentId: Long, childId: Long): ClassificationPair {
        val existing = jdbcTemplate.queryForObject(
            "SELECT c FROM classificationpair AS c WHERE parent.id=? and child.id=?",
            arrayOf(parentId, childId),
            intArrayOf(Types.BIGINT, Types.BIGINT),
            ClassificationPair::class.java
        )

        if (existing != null) {
            return existing
        } else {
            val parent = classificationRepository.findById(parentId)
                ?: throw NoSuchElementException("Classification parent does not exist")
            val child = classificationRepository.findById(childId)
                ?: throw NoSuchElementException("Classification child does not exist")
            val newPair = ClassificationPair(
                parent = parent,
                child = child
            )

            NamedParameterJdbcTemplate(jdbcTemplate).update(
                "INSERT INTO classificationpair (parent_id, child_id) VALUES (:parentId, :childId)",
                mapOf(
                    "parentId" to parentId,
                    "childId" to childId
                )
            )
            return newPair
        }
    }

    /**
     * Finds or creates the pair from parent and child classifications.
     * @param parent the parent classification
     * @param child the child classification
     * @return a ClassificationPair with the given parent and child classifications
     */
    fun createFromClassifications(parent: Classification, child: Classification): ClassificationPair {
        return createFromIds(parent.id!!, child.id!!)
    }
}