package org.wirca.arca.cause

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
import org.wirca.arca.api.model.CauseRename
import org.wirca.arca.api.model.CreatedId
import org.wirca.arca.api.model.LikeState
import org.wirca.arca.api.model.NewCause
import org.wirca.arca.api.model.Position
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import tools.jackson.databind.ObjectMapper
import java.util.Optional

class CauseControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `cause creator can rename a shared-case cause`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(
            id = 7L,
            email = "creator@example.com",
            name = "Creator",
            password = "hash",
            caseIds = sortedSetOf(3L),
        )
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 7L, false))
        `when`(repository.rename(12L, "New name", 7L)).thenReturn(1)
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())

        CauseController(repository, users, CaseEventStream(0L)).renameCause(12L, CauseRename(" New name "))
        verify(repository).rename(12L, "New name", 7L)
    }

    @Test
    fun `case member can create a cause`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(
            id = 7L,
            email = "creator@example.com",
            name = "Creator",
            password = "hash",
            caseIds = sortedSetOf(3L),
        )
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        `when`(repository.createChild(12L, "New cause", 7L)).thenReturn(13L)
        `when`(repository.findEventNode(12L)).thenReturn(CauseEventNode(12L, "Root", 10L, 100, 100, true))
        `when`(repository.findEventNode(13L)).thenReturn(CauseEventNode(13L, "New cause", 7L, 106, 106))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())
        val events = CaseEventStream(0L)

        val created = CauseController(repository, users, events).addCause(12L, NewCause(" New cause ", classify = true))

        assertEquals(CreatedId(13L), created)
        verify(repository).createChild(12L, "New cause", 7L)
        assertEquals(
            "addcauseevent",
            events.awaitEvents(3L, 0L, 0L).single().data["type"],
        )
        assertEquals("13", events.awaitEvents(3L, 0L, 0L).single().data["causeTo"])
        assertEquals("106", events.awaitEvents(3L, 0L, 0L).single().data["x"])
        assertEquals("106", events.awaitEvents(3L, 0L, 0L).single().data["y"])
        assertEquals("106", events.awaitEvents(3L, 0L, 0L).single().data["absoluteX"])
        assertEquals("106", events.awaitEvents(3L, 0L, 0L).single().data["absoluteY"])
    }

    @Test
    fun `cannot create cause in inaccessible private case`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val visitor = User(id = 8L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CauseController(repository, users, CaseEventStream(0L)).addCause(12L, NewCause("New cause"))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `coordinates of a public case open to anonymous editing can be updated without login`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 7L, false, anonymousEditing = true))
        `when`(repository.updateCoordinates(12L, -25, 80)).thenReturn(1)
        SecurityContextHolder.clearContext()

        CauseController(repository, users, CaseEventStream(0L)).moveCause(12L, Position(-25, 80))

        verify(repository).updateCoordinates(12L, -25, 80)
    }

    @Test
    fun `private case coordinates require case access`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 7L, false))
        SecurityContextHolder.clearContext()

        val exception = assertThrows<ResponseStatusException> {
            CauseController(repository, users, CaseEventStream(0L)).moveCause(12L, Position(4, 5))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `case owner may add duplicate cause likes`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val owner = User(id = 10L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 7L, false))
        `when`(repository.findLikeState(12L, 10L, 10L))
            .thenReturn(CauseLikeState(1, true, true), CauseLikeState(2, true, true))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, emptyList())

        val state = CauseController(repository, users, CaseEventStream(0L)).likeCause(12L)

        assertEquals(LikeState(count = 2, hasLiked = true, isOwner = true), state)
        verify(repository).addLike(12L, 10L, true)
    }

    @Test
    fun `like state is written with the property names of the API`() {
        val json = ObjectMapper().writeValueAsString(LikeState(count = 2, hasLiked = true, isOwner = false))
        val response = ObjectMapper().readTree(json)

        assertEquals(2, response.get("count").asInt())
        assertEquals(true, response.get("hasLiked").asBoolean())
        assertEquals(false, response.get("isOwner").asBoolean())
    }

    @Test
    fun `cannot rename causes in inaccessible private cases`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 8L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 8L, false))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CauseController(repository, users, CaseEventStream(0L)).renameCause(12L, CauseRename("New name"))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `cause owner can delete non-root cause`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val owner = User(id = 10L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        `when`(repository.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 7L, false))
        `when`(repository.findEventNode(12L)).thenReturn(CauseEventNode(12L, "Cause", 7L, 0, 0))
        `when`(repository.deleteCause(12L, 10L)).thenReturn(true)
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, emptyList())
        val events = CaseEventStream(0L)

        CauseController(repository, users, events).deleteCause(12L)

        verify(repository).deleteCause(12L, 10L)
        assertEquals("deletecauseevent", events.awaitEvents(3L, 0L, 0L).single().data["type"])
    }

    @Test
    fun `cause creator cannot delete root cause`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val creator = User(id = 7L, email = "creator@example.com", name = "Creator", password = "hash")
        `when`(users.findByEmail(creator.email)).thenReturn(Optional.of(creator))
        `when`(repository.findAccess(1L)).thenReturn(CauseAccess(3L, 10L, false, 7L, true))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(creator.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CauseController(repository, users, CaseEventStream(0L)).deleteCause(1L)
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `root cause cannot be renamed`() {
        val repository = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val owner = User(id = 10L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        `when`(repository.findAccess(1L)).thenReturn(CauseAccess(3L, 10L, false, 10L, true))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            CauseController(repository, users, CaseEventStream(0L)).renameCause(1L, CauseRename("New root"))
        }

        assertEquals(403, exception.statusCode.value())
    }
}
