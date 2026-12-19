package org.wirca.arca.classification

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.context.support.StaticMessageSource
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.ui.ExtendedModelMap
import org.wirca.arca.casepage.CasePageAccess
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.user.UserRepository

class ClassificationViewControllerTest {

    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `classification table exposes the migrated case and JSON model`() {
        val repository = mock(RcaCaseRepository::class.java)
        `when`(repository.getRcaCase("public")).thenReturn(
            RcaCase(id = 1L, caseName = "Public", URLHash = "public", isCasePublic = true),
        )
        val controller = ClassificationTableController(
            CasePageAccess(repository, mock(UserRepository::class.java)),
            StaticMessageSource().apply { setUseCodeAsDefaultMessage(true) },
        )
        val model = ExtendedModelMap()

        assertEquals("ClassificationTableController/index", controller.index("public", model, MockHttpServletRequest()))
        assertEquals("Public", (model.getAttribute("rcaCase") as RcaCase).caseName)
        assertEquals(
            listOf("classificationTablePage.total"),
            (model.getAttribute("classificationTable") as ClassificationTableData).rowNames,
        )
    }

    @Test
    fun `private dimension diagram asks an anonymous visitor to log in`() {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("anonymousUser", null)
        val repository = mock(RcaCaseRepository::class.java)
        `when`(repository.getRcaCase("private")).thenReturn(
            RcaCase(id = 2L, caseName = "Private", URLHash = "private", ownerId = 9L),
        )
        val controller = DimensionDiagramController(CasePageAccess(repository, mock(UserRepository::class.java)))

        assertEquals("redirect:/", controller.show("private", ExtendedModelMap(), MockHttpServletRequest()))
    }
}
