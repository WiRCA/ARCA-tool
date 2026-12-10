package org.wirca.arca.user

import java.time.Duration
import java.time.Instant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PasswordResetTest {
    private val start = Instant.parse("2026-12-10T12:00:00Z")

    @Test
    fun `the fourth mail within an hour is refused and the third link stays valid`() {
        val reset = PasswordReset(userId = 1L)
        listOf("first", "second", "third").forEachIndexed { minute, token ->
            assertTrue(reset.replaceLink(token, start + Duration.ofMinutes(minute.toLong())))
        }

        assertFalse(reset.replaceLink("fourth", start + Duration.ofMinutes(59)))

        assertEquals("third", reset.tokenHash)
        assertEquals(start + Duration.ofMinutes(62), reset.expires)
    }

    @Test
    fun `mails are counted again after an hour`() {
        val reset = PasswordReset(userId = 1L)
        repeat(3) { reset.replaceLink("old", start) }

        assertTrue(reset.replaceLink("new", start + Duration.ofHours(1)))
        assertEquals(1, reset.mailCount)
    }
}
