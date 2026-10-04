package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.util.MultiValueMap
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CompanySize
import org.wirca.arca.rca.RcaCaseForm
import org.wirca.arca.rca.RcaCaseType

internal object LegacyRcaCaseFormAdapter {
    fun toForm(parameters: MultiValueMap<String, String>): RcaCaseForm {
        val importId = parameters.singleValue("rcaCase.importId")
        if (!importId.isNullOrBlank()) {
            badRequest("Importing an existing RCA case is not supported by the migrated route.")
        }

        return RcaCaseForm(
            caseName = parameters.singleValue("rcaCase.caseName").orEmpty(),
            caseType = parameters.numericValue("rcaCase.caseTypeValue")?.let { value ->
                RcaCaseType.valueOf(value) ?: badRequest("Invalid rcaCase.caseTypeValue.")
            } ?: RcaCaseForm().caseType,
            problemName = parameters.singleValue("problemName").orEmpty(),
            description = parameters.singleValue("rcaCase.description").orEmpty(),
            caseGoals = parameters.singleValue("rcaCase.caseGoals").orEmpty(),
            companyName = parameters.singleValue("rcaCase.companyName").orEmpty(),
            companySize = parameters.numericValue("rcaCase.companySizeValue")?.let { value ->
                if (value == -1) null else CompanySize.valueOf(value)
                    ?: badRequest("Invalid rcaCase.companySizeValue.")
            } ?: RcaCaseForm().companySize,
            companyProducts = parameters.singleValue("rcaCase.companyProducts").orEmpty(),
            isMultinational = parameters.booleanValue("rcaCase.isMultinational"),
            isCasePublic = parameters.booleanValue("rcaCase.isCasePublic"),
        )
    }

    private fun MultiValueMap<String, String>.numericValue(name: String): Int? {
        val raw = singleValue(name) ?: return null
        return raw.toIntOrNull() ?: badRequest("Invalid $name.")
    }

    private fun MultiValueMap<String, String>.booleanValue(name: String): Boolean {
        val raw = singleValue(name) ?: return false
        return when (raw.trim().lowercase()) {
            "true" -> true
            "false" -> false
            else -> badRequest("Invalid $name.")
        }
    }

    private fun MultiValueMap<String, String>.singleValue(name: String): String? {
        val values = this[name] ?: return null
        if (values.size != 1) {
            badRequest("Expected one value for $name.")
        }
        return values.single()
    }

    private fun badRequest(message: String): Nothing =
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, message)
}
