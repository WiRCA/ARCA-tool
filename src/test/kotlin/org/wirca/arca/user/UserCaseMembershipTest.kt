package org.wirca.arca.user

import jakarta.persistence.ElementCollection
import jakarta.persistence.FetchType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UserCaseMembershipTest {
    @Test
    fun `case membership is available after repository session closes`() {
        val mapping = User::class.java.getDeclaredField("caseIds")
            .getAnnotation(ElementCollection::class.java)

        assertEquals(FetchType.EAGER, mapping.fetch)
    }

    @Test
    fun `case membership remains sorted and idempotent`() {
        val user = User(
            id = 1L,
            email = "user@example.com",
            name = "User",
            password = "hash",
        )

        assertTrue(user.addRcaCase(20L))
        assertTrue(user.addRcaCase(10L))
        assertFalse(user.addRcaCase(10L))
        assertEquals(listOf(10L, 20L), user.caseIds.toList())
        assertTrue(user.canAccessCase(10L))
        assertFalse(user.canAccessCase(99L))
    }

    @Test
    fun `removing membership is idempotent`() {
        val user = User(caseIds = sortedSetOf(10L, 20L))

        assertTrue(user.removeRcaCase(10L))
        assertFalse(user.removeRcaCase(10L))
        assertEquals(listOf(20L), user.caseIds.toList())
    }
}
