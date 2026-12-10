package org.wirca.arca.user

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.security.MessageDigest
import java.util.Base64

class RegisterInvitationHashTest {

    @Test
    fun `sha256 invitation hash format remains accepted`() {
        val rawHash = "ABCDEF1234"
        val encoded = hashInvitation(rawHash, "SHA-256")

        assertTrue(InvitationToken.matches(rawHash, encoded))
    }

    @Test
    fun `legacy sha1 invitation hash format is accepted`() {
        val rawHash = "ABCDEF1234"

        assertTrue(InvitationToken.matches(rawHash, hashInvitation(rawHash, "SHA-1")))
    }

    @Test
    fun `wrong and blank invitation hashes are rejected`() {
        val rawHash = "ABCDEF1234"

        assertFalse(InvitationToken.matches(rawHash, "wrong"))
        assertFalse(InvitationToken.matches(rawHash, ""))
        assertFalse(InvitationToken.matches(rawHash, "   "))
    }

    private fun hashInvitation(value: String, algorithm: String): String {
        val digestHex = MessageDigest.getInstance(algorithm)
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))
    }
}
