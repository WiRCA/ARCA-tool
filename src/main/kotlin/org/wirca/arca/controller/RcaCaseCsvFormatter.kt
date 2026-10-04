package org.wirca.arca.controller

import org.springframework.context.MessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.wirca.arca.rca.Cause
import org.wirca.arca.rca.RcaCase

class RcaCaseCsvFormatter(private val messageSource: MessageSource) {
    fun format(rcaCase: RcaCase): String = buildString {
        append(csv(message("rcaCase.csv.caseName")))
        append(';')
        append(csv(rcaCase.caseName))
        appendLine(";")
        appendLine()
        append(csv(message("rcaCase.csv.causeID"))).append(';')
        append(csv(message("rcaCase.csv.causeName"))).append(';')
        append(csv(message("rcaCase.csv.causedById"))).append(';')
        append(csv(message("rcaCase.csv.relations"))).appendLine(';')

        rcaCase.causes
            .sortedWith(compareBy({ it.id == null }, { it.id ?: Long.MAX_VALUE }))
            .forEach { cause ->
                append(cause.id?.toString().orEmpty())
                append(';')
                append(csv(cause.name))
                append(';')
                append(csv(cause.getCauses().mapNotNull(Cause::id).sorted().joinToString(", ")))
                append(';')
                append(csv(incidentRelationIds(cause)))
                appendLine(';')
            }
    }

    private fun incidentRelationIds(cause: Cause): String =
        (cause.causeRelations + cause.effectRelations)
            .mapNotNull { it.id }
            .distinct()
            .sorted()
            .joinToString(", ")

    private fun message(key: String): String =
        messageSource.getMessage(key, null, LocaleContextHolder.getLocale())

    private fun csv(value: String): String =
        "\"${value.replace("\"", "\"\"").replace("\r", " ").replace("\n", " ")}\""
}
