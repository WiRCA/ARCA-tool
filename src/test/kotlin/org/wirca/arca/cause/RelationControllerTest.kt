package org.wirca.arca.cause

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.model.NewRelation
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.user.UserRepository

class RelationControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `anonymous user can add relation within a public case open to anonymous editing`() {
        val causes = mock(CauseRepository::class.java)
        val relations = mock(RelationRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(11L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(relations.createByCauseIds(11L, 12L)).thenReturn(1)
        SecurityContextHolder.clearContext()
        val events = CaseEventStream(0L)

        RelationController(causes, relations, users, events).addRelation(11L, NewRelation(12L))

        verify(relations).createByCauseIds(11L, 12L)
        assertEquals("addrelationevent", events.awaitEvents(3L, 0L, 0L).single().data["type"])
    }

    @Test
    fun `relation endpoints reject causes from different cases`() {
        val causes = mock(CauseRepository::class.java)
        val relations = mock(RelationRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(11L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(causes.findAccess(13L)).thenReturn(CauseAccess(4L, 10L, true, 10L, false, anonymousEditing = true))
        SecurityContextHolder.clearContext()

        val exception = assertThrows<ResponseStatusException> {
            RelationController(causes, relations, users, CaseEventStream(0L)).addRelation(11L, NewRelation(13L))
        }

        assertEquals(400, exception.statusCode.value())
    }

    @Test
    fun `private case relation requires membership`() {
        val causes = mock(CauseRepository::class.java)
        val relations = mock(RelationRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(11L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, false, 10L, false))
        SecurityContextHolder.clearContext()

        val exception = assertThrows<ResponseStatusException> {
            RelationController(causes, relations, users, CaseEventStream(0L)).addRelation(11L, NewRelation(12L))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `delete preserves direction and reports missing relation`() {
        val causes = mock(CauseRepository::class.java)
        val relations = mock(RelationRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(11L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(relations.deleteByCauseIds(11L, 12L)).thenReturn(0)
        SecurityContextHolder.clearContext()

        val exception = assertThrows<ResponseStatusException> {
            RelationController(causes, relations, users, CaseEventStream(0L)).deleteRelation(11L, 12L)
        }

        assertEquals(404, exception.statusCode.value())
        verify(relations).deleteByCauseIds(11L, 12L)
    }
}
