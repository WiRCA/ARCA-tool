package org.wirca.arca.controller

object MonitoringCsvFormatter {
    fun format(
        showCauses: Boolean,
        showCorrections: Boolean,
        causes: List<MonitoringCauseRow>,
        corrections: List<MonitoringCorrectionRow>,
    ): String = buildString {
        if (showCauses) {
            if (showCorrections) {
                appendLine("Number of corrections;Cause and correction name;Related case and correction description;Status;Score")
                causes.forEach { cause ->
                    append(cause.correctionCount).append(';')
                    append(csv(cause.name)).append(';')
                    append(csv(cause.caseName)).append(';')
                    append(cause.status.name).append(';')
                    append(cause.likes).appendLine(';')
                    corrections.filter { it.causeId == cause.id }.forEach { correction ->
                        append(';')
                        append(csv(correction.name)).append(';')
                        append(csv(correction.description)).append(';')
                        append(correction.status.name).append(';')
                        append(correction.likes).appendLine(';')
                    }
                }
            } else {
                appendLine("Cause name;Related case;Status;Score")
                causes.forEach { cause ->
                    append(csv(cause.name)).append(';')
                    append(csv(cause.caseName)).append(';')
                    append(cause.status.name).append(';')
                    append(cause.likes).appendLine(';')
                }
            }
        } else if (showCorrections) {
            appendLine("Correction name;Correction description;Related case;Status;Score")
            corrections.forEach { correction ->
                append(csv(correction.name)).append(';')
                append(csv(correction.description)).append(';')
                append(csv(correction.caseName)).append(';')
                append(correction.status.name).append(';')
                append(correction.likes).appendLine(';')
            }
        }
    }

    private fun csv(value: String): String =
        "\"${value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ")}\""
}
