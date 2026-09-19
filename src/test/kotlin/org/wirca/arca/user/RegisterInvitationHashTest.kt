package org.wirca.arca.user

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest
import java.util.Base64

class RegisterInvitationHashTest {

    @Test
    fun `legacy invitation hash format matches old sha1 hex then base64 encoding`() {
        val rawHash = "ABCDEF1234"
        val digestHex = MessageDigest.getInstance("SHA-1")
            .digest(rawHash.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val legacyEncoded = Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))

        assertTrue(matchesInvitationHashLegacy(rawHash, legacyEncoded))
    }
}
