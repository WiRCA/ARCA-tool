package org.wirca.arca.controller

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.ui.ExtendedModelMap
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.RcaCase
import org.wirca.arca.rca.RcaCaseRepository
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
        val controller = ClassificationTableController(repository, mock(UserRepository::class.java))
        val model = ExtendedModelMap()

        assertEquals("ClassificationTableController/index", controller.index("public", model))
        assertEquals("Public", (model.getAttribute("rcaCase") as RcaCase).caseName)
        assertEquals(true, (model.getAttribute("classificationTableJson") as String).contains("\"table\""))
    }

    @Test
    fun `private dimension diagram rejects an unauthenticated visitor`() {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("anonymousUser", null)
        val repository = mock(RcaCaseRepository::class.java)
        `when`(repository.getRcaCase("private")).thenReturn(
            RcaCase(id = 2L, caseName = "Private", URLHash = "private", ownerId = 9L),
        )
        val controller = DimensionDiagramController(repository, mock(UserRepository::class.java))

        assertThrows<ResponseStatusException> {
            controller.show("private", ExtendedModelMap())
        }
    }
}
