package org.wirca.arca.controller

import com.fasterxml.jackson.annotation.JsonProperty
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.ui.ExtendedModelMap
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CauseAccess
import org.wirca.arca.rca.CauseRepository
import org.wirca.arca.rca.CorrectionAccess
import org.wirca.arca.rca.CorrectionLikeState
import org.wirca.arca.rca.CorrectionRepository
import org.wirca.arca.rca.CorrectionSummary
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
        val causes = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 11L, email = "member@example.com", name = "Member", password = "hash", caseIds = sortedSetOf(3L))
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.findAccess(5L)).thenReturn(CorrectionAccess(3L, 10L, false))
        `when`(repository.findLikeState(5L, 11L, 10L)).thenReturn(CorrectionLikeState(1, true, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())

        val state = CorrectionController(repository, users, causes, CaseEventStream(0L)).like(5L)

        assertEquals(CorrectionLikeState(1, true, false), state)
        verify(repository).addLike(5L, 11L)
    }

    @Test
    fun `legacy correction like action uses query-style id and same authorization`() {
        val repository = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 11L, email = "member@example.com", name = "Member", password = "hash", caseIds = sortedSetOf(3L))
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.findAccess(5L)).thenReturn(CorrectionAccess(3L, 10L, false))
        `when`(repository.findLikeState(5L, 11L, 10L)).thenReturn(CorrectionLikeState(1, true, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())

        val state = CorrectionController(repository, users, mock(CauseRepository::class.java), CaseEventStream(0L))
            .legacyLike(5L)

        assertEquals(CorrectionLikeState(1, true, false), state)
        verify(repository).addLike(5L, 11L)
    }

    @Test
    fun `correction like response declares legacy JSON field names`() {
        assertEquals(
            "hasliked",
            CorrectionLikeState::class.java.getMethod("getHasLiked").getAnnotation(JsonProperty::class.java).value,
        )
        assertEquals(
            "isowner",
            CorrectionLikeState::class.java.getMethod("isOwner").getAnnotation(JsonProperty::class.java).value,
        )
    }

    @Test
    fun `anonymous user cannot like a correction`() {
        SecurityContextHolder.clearContext()
        val repository = mock(CorrectionRepository::class.java)

        val exception = assertThrows<ResponseStatusException> {
            CorrectionController(repository, mock(UserRepository::class.java), mock(CauseRepository::class.java), CaseEventStream(0L)).like(5L)
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `case member can add corrective action`() {
        val corrections = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val causes = mock(CauseRepository::class.java)
        val member = User(id = 11L, email = "member@example.com", name = "Member", password = "hash", caseIds = sortedSetOf(3L))
        `when`(users.findByEmail(member.email)).thenReturn(Optional.of(member))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        `when`(corrections.createForCause(12L, "Improve process", "Document the revised procedure")).thenReturn(8L)
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(member.email, null, emptyList())

        CorrectionController(corrections, users, causes, CaseEventStream(0L))
            .addCorrection(12L, "Improve process", "Document the revised procedure")

        verify(corrections).createForCause(12L, "Improve process", "Document the revised procedure")
    }

    @Test
    fun `anonymous user may add corrective action to a public case open to anonymous editing`() {
        val corrections = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val causes = mock(CauseRepository::class.java)
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(corrections.createForCause(12L, "Improve process", "Document the revised procedure")).thenReturn(8L)
        SecurityContextHolder.clearContext()

        CorrectionController(corrections, users, causes, CaseEventStream(0L))
            .addCorrection(12L, "Improve process", "Document the revised procedure")

        verify(corrections).createForCause(12L, "Improve process", "Document the revised procedure")
    }

    @Test
    fun `visitor cannot add corrective action to private case`() {
        val corrections = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        val causes = mock(CauseRepository::class.java)
        val visitor = User(id = 12L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CorrectionController(corrections, users, causes, CaseEventStream(0L))
                .addCorrection(12L, "Improve process", "Document the revised procedure")
        }

        assertEquals(403, exception.statusCode.value())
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

        val view = CorrectionController(corrections, users, causes, CaseEventStream(0L)).getCorrections(12L, model)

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
            CorrectionController(corrections, users, causes, CaseEventStream(0L)).getCorrections(12L, ExtendedModelMap())
        }

        assertEquals(403, exception.statusCode.value())
    }
}
