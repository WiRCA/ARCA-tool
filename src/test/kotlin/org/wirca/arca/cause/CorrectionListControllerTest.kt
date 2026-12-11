package org.wirca.arca.cause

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
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class CorrectionListControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `anonymous user can fetch corrections for public case`() {
        val corrections = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val causes = mock(CauseRepository::class.java)
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(corrections.findByCauseId(12L, null))
            .thenReturn(listOf(CorrectionSummary(20L, "Fix", "Description", 0, false)))
        SecurityContextHolder.clearContext()
        val model = ExtendedModelMap()

        val view = CorrectionListController(corrections, causes, users).corrections(12L, model)

        assertEquals("CorrectionController/getCorrections", view)
        assertEquals(false, model.getAttribute("canLikeCorrections"))
        assertEquals(listOf(CorrectionSummary(20L, "Fix", "Description", 0, false)), model.getAttribute("corrections"))
    }

    @Test
    fun `user without membership cannot fetch private case corrections`() {
        val corrections = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val causes = mock(CauseRepository::class.java)
        val visitor = User(id = 12L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CorrectionListController(corrections, causes, users).corrections(12L, ExtendedModelMap())
        }

        assertEquals(403, exception.statusCode.value())
    }
}
