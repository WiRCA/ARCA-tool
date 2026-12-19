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
import java.sql.ResultSet

@Repository
class ClassificationPairRepository(
    @Qualifier("mainDbJdbcTemplate") private val jdbcTemplate: JdbcTemplate,
    private val classificationRepository: ClassificationRepository,
) {
    @Transactional(transactionManager = "mainDbTransactionManager")
    fun replaceForCause(causeId: Long, classificationPairs: List<Pair<Long, Long>>): Boolean {
        val caseId = jdbcTemplate.query(
            "SELECT rcaCaseId FROM cause WHERE id = ?",
            { rs, _ -> rs.getLong("rcaCaseId") },
            causeId,
        ).firstOrNull() ?: return false
        val distinctPairs = classificationPairs.distinct()
        val classificationIds = distinctPairs.flatMap { listOf(it.first, it.second) }.distinct()
        if (classificationIds.isNotEmpty()) {
            val placeholders = classificationIds.joinToString(",") { "?" }
            val validCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM classification WHERE rcaCaseId = ? AND id IN ($placeholders)",
                Int::class.java,
                *(listOf(caseId) + classificationIds).toTypedArray(),
            ) ?: 0
            if (validCount != classificationIds.size) {
                throw IllegalArgumentException("All classifications must belong to the cause's RCA case")
            }
        }

        val pairIds = distinctPairs.map { (parentId, childId) ->
            createFromIds(parentId, childId).id
                ?: error("Creating classification pair $parentId:$childId returned no generated id")
        }
        jdbcTemplate.update("DELETE FROM cause_classificationpair WHERE cause_id = ?", causeId)
        pairIds.forEach { pairId ->
            jdbcTemplate.update(
                "INSERT INTO cause_classificationpair (cause_id, classifications_id) VALUES (?, ?)",
                causeId,
                pairId,
            )
        }
        return true
    }

    /**
     * Finds or creates the pair from parent and child IDs.
     * @param parentId the ID of the parent classification
     * @param childId the ID of the child classification
     * @return a ClassificationPair with the given parent and child IDs
     */
    fun createFromIds(parentId: Long, childId: Long): ClassificationPair {
        val existing = jdbcTemplate.query(
            """
                SELECT id, parent_id, child_id
                FROM classificationpair
                WHERE parent_id = ? AND child_id = ?
            """.trimIndent(),
            *arrayOf(parentId, childId),
        ) { rs: ResultSet, _: Int -> mapRow(rs) }.firstOrNull()

        if (existing != null) {
            return existing
        }

        val parent = classificationRepository.findById(parentId)
            ?: throw NoSuchElementException("Classification parent does not exist")
        val child = classificationRepository.findById(childId)
            ?: throw NoSuchElementException("Classification child does not exist")
        val keyHolder = GeneratedKeyHolder()
        jdbcTemplate.update({ connection ->
            connection.prepareStatement(
                "INSERT INTO classificationpair (parent_id, child_id) VALUES (?, ?)",
                arrayOf("id"),
            ).apply {
                setLong(1, parentId)
                setLong(2, childId)
            }
        }, keyHolder)

        return ClassificationPair(
            id = keyHolder.key?.toLong(),
            parent = parent,
            child = child,
        )
    }

    /**
     * Finds or creates the pair from parent and child classifications.
     * @param parent the parent classification
     * @param child the child classification
     * @return a ClassificationPair with the given parent and child classifications
     */
    fun createFromClassifications(parent: Classification, child: Classification): ClassificationPair {
        val parentId = parent.id ?: throw IllegalArgumentException("Parent classification must have an id")
        val childId = child.id ?: throw IllegalArgumentException("Child classification must have an id")
        return createFromIds(parentId, childId)
    }

    fun findByCauseId(causeId: Long): List<ClassificationPair> =
        jdbcTemplate.query(
            """
                SELECT p.id, p.parent_id, p.child_id
                FROM classificationpair p
                JOIN cause_classificationpair cp
                  ON cp.classifications_id = p.id
                WHERE cp.cause_id = ?
                ORDER BY p.id
            """.trimIndent(),
            *arrayOf(causeId),
        ) { rs: ResultSet, _: Int -> mapRow(rs) }

    private fun mapRow(rs: ResultSet): ClassificationPair {
        val parentId = rs.getLong("parent_id")
        val childId = rs.getLong("child_id")
        val parent = classificationRepository.findById(parentId)
            ?: throw IllegalStateException("Classification parent $parentId does not exist")
        val child = classificationRepository.findById(childId)
            ?: throw IllegalStateException("Classification child $childId does not exist")
        return ClassificationPair(
            id = rs.getLong("id"),
            parent = parent,
            child = child,
        )
    }
}