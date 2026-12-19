package org.wirca.arca.casepage

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class CaseEventControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `public case permits event polling and returns an async event batch`() {
        val cases = mock(RcaCaseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val stream = CaseEventStream(0L)
        val event = stream.publish(5L, mapOf("type" to "addrelationevent"))
        `when`(cases.findWithoutCauses("public-case")).thenReturn(RcaCase(id = 5L, caseName = "Public", URLHash = "public-case", isCasePublic = true))
        SecurityContextHolder.clearContext()

        val response = CaseEventController(cases, users, stream).waitMessages("public-case", 0L).call()

        assertEquals(listOf(event), response)
    }

    @Test
    fun `private case polling requires owner or membership`() {
        val cases = mock(RcaCaseRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(cases.findWithoutCauses("private-case"))
            .thenReturn(RcaCase(id = 5L, caseName = "Private", URLHash = "private-case", ownerId = 10L))
        val visitor = User(id = 11L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CaseEventController(cases, users, CaseEventStream(0L)).waitMessages("private-case", 0L)
        }

        assertEquals(403, exception.statusCode.value())

        visitor.addRcaCase(5L)
        val stream = CaseEventStream(0L)
        val event = stream.publish(5L, mapOf("type" to "changed"))
        assertEquals(listOf(event), CaseEventController(cases, users, stream).waitMessages("private-case", 0L).call())
    }

    @Test
    fun `negative cursor is rejected`() {
        val controller = CaseEventController(
            mock(RcaCaseRepository::class.java),
            mock(UserRepository::class.java),
            CaseEventStream(0L),
        )
        val exception = assertThrows<ResponseStatusException> {
            controller.waitMessages("any-case", -1L)
        }
        assertEquals(400, exception.statusCode.value())
    }

    @Test
    fun `stale event cursor returns gone so the graph client can reload`() {
        val cases = mock(RcaCaseRepository::class.java)
        val stream = CaseEventStream(0L)
        repeat(201) { stream.publish(5L, mapOf("type" to "changed")) }
        `when`(cases.findWithoutCauses("public-case")).thenReturn(
            RcaCase(id = 5L, caseName = "Public", URLHash = "public-case", isCasePublic = true),
        )

        val exception = assertThrows<ResponseStatusException> {
            CaseEventController(cases, mock(UserRepository::class.java), stream)
                .waitMessages("public-case", 0L).call()
        }

        assertEquals(410, exception.statusCode.value())
    }
}
