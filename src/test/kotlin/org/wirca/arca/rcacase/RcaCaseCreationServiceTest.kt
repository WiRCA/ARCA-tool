package org.wirca.arca.rcacase

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.jdbc.core.JdbcTemplate
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.classification.ClassificationRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

class RcaCaseCreationServiceTest {
    @Test
    fun `creates root problem and synchronizes user case membership`() {
        val cases = object : RcaCaseRepository(mock(JdbcTemplate::class.java)) {
            override fun save(rcaCase: RcaCase): RcaCase {
                rcaCase.id = 11L
                return rcaCase
            }

            override fun update(rcaCase: RcaCase): RcaCase = rcaCase
        }
        val causes = mock(CauseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val service = RcaCaseCreationService(cases, causes, users, mock(ClassificationRepository::class.java))
        val user = User(id = 7L, email = "owner@example.com", name = "Owner", password = "hash")
        val root = Cause(id = 22L, name = "Initial problem", creatorId = 7L)

        `when`(causes.createRoot(11L, "Initial problem", 7L)).thenReturn(root)

        val created = service.create(
            RcaCaseForm(caseName = "Case", problemName = "Initial problem", isMultinational = true),
            user,
        )

        assertEquals(11L, created.id)
        assertTrue(created.isMultinational)
        assertEquals(root, created.problem)
        assertTrue(user.canAccessCase(11L))
        verify(users).addCase(7L, 11L)
    }
}
