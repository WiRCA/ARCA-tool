package org.wirca.arca.controller

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CompanySize
import org.wirca.arca.rca.RcaCaseForm
import org.wirca.arca.rca.RcaCaseType

class LegacyRcaCaseFormAdapterTest {
    @Test
    fun `maps every surviving Play form field and numeric enum values`() {
        val parameters = params(
            "rcaCase.caseName" to "Case name",
            "rcaCase.caseTypeValue" to "2",
            "problemName" to "Problem name",
            "rcaCase.description" to "Description",
            "rcaCase.caseGoals" to "Goals",
            "rcaCase.companyName" to "Company",
            "rcaCase.companySizeValue" to "3",
            "rcaCase.companyProducts" to "Products",
            "rcaCase.isMultinational" to "true",
            "rcaCase.isCasePublic" to "false",
            "rcaCase.importId" to "",
        )

        val form = LegacyRcaCaseFormAdapter.toForm(parameters)

        assertEquals("Case name", form.caseName)
        assertEquals(RcaCaseType.HR, form.caseType)
        assertEquals("Problem name", form.problemName)
        assertEquals("Description", form.description)
        assertEquals("Goals", form.caseGoals)
        assertEquals("Company", form.companyName)
        assertEquals(CompanySize.HUNDRED, form.companySize)
        assertEquals("Products", form.companyProducts)
        assertTrue(form.isMultinational)
        assertFalse(form.isCasePublic)
    }

    @Test
    fun `converts each legacy numeric case type and company size`() {
        RcaCaseType.entries.forEach { type ->
            assertEquals(
                type,
                LegacyRcaCaseFormAdapter.toForm(params("rcaCase.caseTypeValue" to type.value.toString())).caseType,
            )
        }
        CompanySize.entries.forEach { size ->
            assertEquals(
                size,
                LegacyRcaCaseFormAdapter.toForm(params("rcaCase.companySizeValue" to size.value.toString())).companySize,
            )
        }
    }

    @Test
    fun `absent values keep blank or false values and existing enum defaults`() {
        val form = LegacyRcaCaseFormAdapter.toForm(LinkedMultiValueMap())

        assertEquals(
            RcaCaseForm().copy(
                caseName = "",
                problemName = "",
                description = "",
                caseGoals = "",
                companyName = "",
                companyProducts = "",
                isMultinational = false,
                isCasePublic = false,
            ),
            form,
        )
    }

    @Test
    fun `company size unselected sentinel maps to existing default`() {
        assertEquals(
            RcaCaseForm().companySize,
            LegacyRcaCaseFormAdapter.toForm(params("rcaCase.companySizeValue" to "-1")).companySize,
        )
    }

    @Test
    fun `invalid numeric enum and boolean values are rejected`() {
        listOf(
            params("rcaCase.caseTypeValue" to "unknown"),
            params("rcaCase.caseTypeValue" to "99"),
            params("rcaCase.companySizeValue" to "unknown"),
            params("rcaCase.companySizeValue" to "-2"),
            params("rcaCase.isMultinational" to "yes"),
            params("rcaCase.isCasePublic" to "1"),
        ).forEach { parameters ->
            assertBadRequest { LegacyRcaCaseFormAdapter.toForm(parameters) }
        }
    }

    @Test
    fun `blank import selection is supported but nonblank import is rejected`() {
        assertEquals(
            RcaCaseForm().caseType,
            LegacyRcaCaseFormAdapter.toForm(params("rcaCase.importId" to "")).caseType,
        )
        assertEquals(
            RcaCaseForm().caseType,
            LegacyRcaCaseFormAdapter.toForm(params("rcaCase.importId" to "  ")).caseType,
        )
        assertBadRequest {
            LegacyRcaCaseFormAdapter.toForm(params("rcaCase.importId" to "42"))
        }
    }

    @Test
    fun `duplicate form values are rejected rather than ambiguously bound`() {
        val parameters = LinkedMultiValueMap<String, String>().apply {
            add("rcaCase.caseName", "first")
            add("rcaCase.caseName", "second")
        }
        assertBadRequest { LegacyRcaCaseFormAdapter.toForm(parameters) }
    }

    private fun params(vararg entries: Pair<String, String>): LinkedMultiValueMap<String, String> =
        LinkedMultiValueMap<String, String>().apply {
            entries.forEach { (name, value) -> add(name, value) }
        }

    private fun assertBadRequest(block: () -> Unit) {
        val exception = assertThrows(ResponseStatusException::class.java, block)
        assertEquals(400, exception.statusCode.value())
    }
}
