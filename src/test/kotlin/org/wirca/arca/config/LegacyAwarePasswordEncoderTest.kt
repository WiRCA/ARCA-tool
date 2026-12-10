package org.wirca.arca.config

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LegacyAwarePasswordEncoderTest {
    @Test
    fun `new passwords are salted and need no upgrade`() {
        val encoded = LegacyAwarePasswordEncoder.encode("password")!!

        assertTrue(encoded != LegacyAwarePasswordEncoder.encode("password"))
        assertTrue(LegacyAwarePasswordEncoder.matches("password", encoded))
        assertFalse(LegacyAwarePasswordEncoder.matches("other", encoded))
        assertFalse(LegacyAwarePasswordEncoder.upgradeEncoding(encoded))
    }

    @Test
    fun `digests of the Play and early Spring applications are accepted and upgraded`() {
        listOf(
            "5baa61e4c9b93f3f0682250b6cf8331b7ee68fd8",
            "5e884898da28047151d0e56f8dc6292773603d0d6aabbdd62a11ef721d1542d8",
        ).forEach { digest ->
            assertTrue(LegacyAwarePasswordEncoder.matches("password", digest))
            assertFalse(LegacyAwarePasswordEncoder.matches("other", digest))
            assertTrue(LegacyAwarePasswordEncoder.upgradeEncoding(digest))
        }
    }

    @Test
    fun `missing and unknown hashes never match`() {
        assertFalse(LegacyAwarePasswordEncoder.matches("password", null))
        assertFalse(LegacyAwarePasswordEncoder.matches("", ""))
        assertFalse(LegacyAwarePasswordEncoder.matches("password", "password"))
    }
}
