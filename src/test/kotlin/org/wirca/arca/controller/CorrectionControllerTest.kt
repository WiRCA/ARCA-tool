package org.wirca.arca.controller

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
import org.wirca.arca.rca.CorrectionAccess
import org.wirca.arca.rca.CorrectionLikeState
import org.wirca.arca.rca.CorrectionRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class CorrectionControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `shared case participant can like correction and receives legacy response fields`() {
        val repository = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 11L, email = "member@example.com", name = "Member", password = "hash", caseIds = sortedSetOf(3L))
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.findAccess(5L)).thenReturn(CorrectionAccess(3L, 10L, false))
        `when`(repository.findLikeState(5L, 11L, 10L)).thenReturn(CorrectionLikeState(1, true, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())

        val state = CorrectionController(repository, users).like(5L)

        assertEquals(CorrectionLikeState(1, true, false), state)
        verify(repository).addLike(5L, 11L)
    }

    @Test
    fun `anonymous user cannot like a correction`() {
        SecurityContextHolder.clearContext()
        val repository = mock(CorrectionRepository::class.java)

        val exception = assertThrows<ResponseStatusException> {
            CorrectionController(repository, mock(UserRepository::class.java)).like(5L)
        }

        assertEquals(403, exception.statusCode.value())
    }
}
