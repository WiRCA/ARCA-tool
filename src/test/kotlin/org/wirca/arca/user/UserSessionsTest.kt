package org.wirca.arca.user

import jakarta.servlet.http.HttpSessionBindingEvent
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextImpl
import org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY

class UserSessionsTest {
    private val sessions = UserSessions()

    private fun signIn(email: String) = MockHttpSession().also { session ->
        val context = SecurityContextImpl(UsernamePasswordAuthenticationToken(email, null, emptyList()))
        session.setAttribute(SPRING_SECURITY_CONTEXT_KEY, context)
        sessions.attributeAdded(HttpSessionBindingEvent(session, SPRING_SECURITY_CONTEXT_KEY, context))
    }

    @Test
    fun `ends the sessions of one user except the given one`() {
        val (current, other) = List(2) { signIn("user@example.com") }
        val somebodyElse = signIn("else@example.com")

        sessions.end("user@example.com", exceptSessionId = current.id)

        assertFalse(current.isInvalid)
        assertTrue(other.isInvalid)
        assertFalse(somebodyElse.isInvalid)
    }

    @Test
    fun `forgets sessions that have signed out`() {
        val session = signIn("user@example.com")
        sessions.attributeRemoved(HttpSessionBindingEvent(session, SPRING_SECURITY_CONTEXT_KEY))

        sessions.end("user@example.com")

        assertFalse(session.isInvalid)
    }
}
