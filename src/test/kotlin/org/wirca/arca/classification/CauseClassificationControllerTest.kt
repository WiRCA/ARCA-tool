package org.wirca.arca.classification

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.model.CauseClassifications
import org.wirca.arca.api.model.ClassificationPair
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.cause.CauseAccess
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class CauseClassificationControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `public case accepts classification pairs and clears on empty input`() {
        val causes = mock(CauseRepository::class.java)
        val pairs = mock(ClassificationPairRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(pairs.replaceForCause(12L, listOf(1L to 2L))).thenReturn(true)
        `when`(pairs.replaceForCause(12L, emptyList())).thenReturn(true)
        SecurityContextHolder.clearContext()
        val controller = CauseClassificationController(causes, pairs, users, CaseEventStream(0L))

        controller.setCauseClassifications(12L, CauseClassifications(listOf(ClassificationPair(1L, 2L))))
        controller.setCauseClassifications(12L, CauseClassifications(emptyList()))

        verify(pairs).replaceForCause(12L, listOf(1L to 2L))
        verify(pairs).replaceForCause(12L, emptyList())
    }

    @Test
    fun `private case requires membership to update classifications`() {
        val causes = mock(CauseRepository::class.java)
        val pairs = mock(ClassificationPairRepository::class.java)
        val users = mock(UserRepository::class.java)
        val visitor = User(id = 12L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CauseClassificationController(causes, pairs, users, CaseEventStream(0L)).setCauseClassifications(12L, CauseClassifications(listOf(ClassificationPair(1L, 2L))))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `classification pair with an invalid id is rejected`() {
        val causes = mock(CauseRepository::class.java)
        val pairs = mock(ClassificationPairRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        SecurityContextHolder.clearContext()

        val exception = assertThrows<ResponseStatusException> {
            CauseClassificationController(causes, pairs, users, CaseEventStream(0L)).setCauseClassifications(12L, CauseClassifications(listOf(ClassificationPair(1L, 0L))))
        }

        assertEquals(400, exception.statusCode.value())
    }
}
