package org.wirca.arca.monitoring

import org.springframework.context.MessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.wirca.arca.controller.csv

class MonitoringCsvFormatter(private val messageSource: MessageSource) {
    fun format(
        showCauses: Boolean,
        showCorrections: Boolean,
        causes: List<MonitoringCauseRow>,
        corrections: List<MonitoringCorrectionRow>,
    ): String = buildString {
        if (showCauses) {
            if (showCorrections) {
                header("monitoring.numberOfCorrections", "monitoring.csv.causeAndCorrectionName", "monitoring.csv.relatedCaseAndCorrectionDescription", "monitoring.status", "monitoring.score")
                causes.forEach { cause ->
                    append(cause.correctionCount).append(';')
                    append(csv(cause.name)).append(';')
                    append(csv(cause.caseName)).append(';')
                    append(message("monitoring.statusCause.${cause.status.name}")).append(';')
                    append(cause.likes).appendLine(';')
                    corrections.filter { it.causeId == cause.id }.forEach { correction ->
                        append(';')
                        append(csv(correction.name)).append(';')
                        append(csv(correction.description)).append(';')
                        append(message("monitoring.statusCorrection.${correction.status.name}")).append(';')
                        append(correction.likes).appendLine(';')
                    }
                }
            } else {
                header("monitoring.causeName", "monitoring.relatedCase", "monitoring.status", "monitoring.score")
                causes.forEach { cause ->
                    append(csv(cause.name)).append(';')
                    append(csv(cause.caseName)).append(';')
                    append(message("monitoring.statusCause.${cause.status.name}")).append(';')
                    append(cause.likes).appendLine(';')
                }
            }
        } else if (showCorrections) {
            header("monitoring.csv.correctionName", "monitoring.csv.correctionDescription", "monitoring.relatedCase", "monitoring.status", "monitoring.score")
            corrections.forEach { correction ->
                append(csv(correction.name)).append(';')
                append(csv(correction.description)).append(';')
                append(csv(correction.caseName)).append(';')
                append(message("monitoring.statusCorrection.${correction.status.name}")).append(';')
                append(correction.likes).appendLine(';')
            }
        }
    }

    private fun StringBuilder.header(vararg keys: String) {
        keys.forEach { append(message(it)).append(';') }
        appendLine()
    }

    private fun message(key: String): String =
        messageSource.getMessage(key, null, LocaleContextHolder.getLocale())
}
