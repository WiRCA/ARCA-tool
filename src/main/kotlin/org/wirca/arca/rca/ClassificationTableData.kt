package org.wirca.arca.rca

data class ClassificationTableData(
    val rowNames: List<String>,
    val columnNames: List<String>,
    val cells: List<List<Cell>>,
) {
    data class Cell(
        val percentOfCauses: Double = 0.0,
        val percentOfProposedCauses: Double = 0.0,
        val percentOfCorrectionCauses: Double = 0.0,
    )

    fun toJson(): String = buildString {
        append("{\"table\":[")
        cells.joinTo(this, separator = ",") { row ->
            row.joinToString(prefix = "[", postfix = "]", separator = ",") { cell ->
                """{"percentOfCauses":${cell.percentOfCauses},"percentOfProposedCauses":${cell.percentOfProposedCauses},"percentOfCorrectionCauses":${cell.percentOfCorrectionCauses}}"""
            }
        }
        append("],\"rowNames\":")
        append(rowNames.toJsonArray())
        append(",\"colNames\":")
        append(columnNames.toJsonArray())
        append("}")
    }

    companion object {
        fun fromCase(rcaCase: RcaCase): ClassificationTableData {
            val pairs = rcaCase.causes
                .flatMap { it.orderedClassifications() }
                .sortedWith(compareBy({ it.child.name }, { it.parent.name }, { it.id ?: Long.MAX_VALUE }))
            val rows = pairs.map { it.child }.distinctBy { it.id ?: it.name }.sortedBy { it.name }
            val columns = pairs.map { it.parent }.distinctBy { it.id ?: it.name }.sortedBy { it.name }
            val total = rcaCase.causes.size.coerceAtLeast(1).toDouble()
            val bodyRows: List<List<Cell>> = rows.map { row ->
                columns.map { column ->
                    val count = rcaCase.causes.count { cause ->
                        cause.orderedClassifications().any { it.child == row && it.parent == column }
                    }
                    Cell(percentOfCauses = count / total * 100.0)
                } + Cell()
            }
            val cells = bodyRows + listOf(List(columns.size + 1) { Cell() })
            return ClassificationTableData(
                rowNames = rows.map { it.name } + "Total",
                columnNames = columns.map { it.name } + "Total",
                cells = cells,
            )
        }

        fun fromCases(rcaCases: Collection<RcaCase>): ClassificationTableData =
            fromCase(RcaCase(causes = rcaCases.flatMap { it.causes }.toMutableSet()))
    }
}

private fun List<String>.toJsonArray(): String =
    joinToString(prefix = "[", postfix = "]", separator = ",") { "\"${it.replace("\\", "\\\\").replace("\"", "\\\"")}\"" }
