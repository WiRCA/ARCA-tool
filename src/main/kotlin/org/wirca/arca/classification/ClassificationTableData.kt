/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.wirca.arca.classification

import org.wirca.arca.rcacase.RcaCase

/**
 * Shares of classified causes by process area (rows, the "where" dimension) and cause class (columns, "what").
 * The last row and column hold the totals.
 */
data class ClassificationTableData(
    val rowNames: List<String>,
    val colNames: List<String>,
    val table: List<List<Cell>>,
) {
    data class Cell(
        val percentOfCauses: Double = 0.0,
        val percentOfProposedCauses: Double = 0.0,
        val percentOfCorrectionCauses: Double = 0.0,
    )

    private data class Count(val causes: Int = 0, val proposed: Int = 0, val corrected: Int = 0) {
        operator fun plus(other: Count) =
            Count(causes + other.causes, proposed + other.proposed, corrected + other.corrected)

        fun toCell(total: Int) =
            if (total == 0) Cell() else Cell(percent(causes, total), percent(proposed, total), percent(corrected, total))

        private fun percent(count: Int, total: Int) = count * 100.0 / total
    }

    companion object {
        fun fromCase(rcaCase: RcaCase, totalName: String = "Total"): ClassificationTableData =
            fromCases(listOf(rcaCase), totalName)

        fun fromCases(rcaCases: Collection<RcaCase>, totalName: String = "Total"): ClassificationTableData {
            val normalizer = ClassificationNormalizer()
            val counts = mutableMapOf<Pair<Classification, Classification>, Count>()
            rcaCases.flatMap { it.causes }.forEach { cause ->
                val single = Count(
                    causes = 1,
                    proposed = if (cause.likes.isNotEmpty()) 1 else 0,
                    corrected = if (cause.corrections.isNotEmpty()) 1 else 0,
                )
                cause.orderedClassifications().forEach { pair ->
                    val key = normalizer.normalize(pair.parent) to normalizer.normalize(pair.child)
                    counts.merge(key, single, Count::plus)
                }
            }

            val rows = counts.keys.map { it.first }.distinct().sortedBy { it.id }
            val columns = counts.keys.map { it.second }.distinct().sortedBy { it.id }
            val total = counts.values.sumOf { it.causes }
            fun sum(values: List<Count>) = values.fold(Count(), Count::plus)

            val body = rows.map { row -> columns.map { column -> counts[row to column] ?: Count() } }
            val bodyWithTotals = body.map { it + sum(it) }
            val totalRow = (0..columns.size).map { index -> sum(bodyWithTotals.map { it[index] }) }

            return ClassificationTableData(
                rowNames = rows.map { it.name } + totalName,
                colNames = columns.map { it.name } + totalName,
                table = (bodyWithTotals + listOf(totalRow)).map { row -> row.map { it.toCell(total) } },
            )
        }
    }
}
