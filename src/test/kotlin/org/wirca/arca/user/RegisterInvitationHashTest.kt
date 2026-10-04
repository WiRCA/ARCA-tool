package org.wirca.arca.user

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.rca.TutorialRcaCaseCreationService
import java.security.MessageDigest
import java.util.Base64

class RegisterInvitationHashTest {

    @Test
    fun `sha256 invitation hash format remains accepted`() {
        val rawHash = "ABCDEF1234"
        val encoded = hashInvitation(rawHash, "SHA-256")

        assertTrue(matchesInvitationHash(rawHash, encoded))
    }

    @Test
    fun `legacy sha1 invitation hash format is accepted`() {
        val rawHash = "ABCDEF1234"

        assertTrue(matchesInvitationHash(rawHash, hashInvitation(rawHash, "SHA-1")))
    }

    @Test
    fun `wrong and blank invitation hashes are rejected`() {
        val rawHash = "ABCDEF1234"

        assertFalse(matchesInvitationHash(rawHash, "wrong"))
        assertFalse(matchesInvitationHash(rawHash, ""))
        assertFalse(matchesInvitationHash(rawHash, "   "))
    }

    private fun matchesInvitationHash(rawHash: String, providedHash: String): Boolean {
        val controller = RegisterController(
            userRepository = mock(UserRepository::class.java),
            invitationRepository = mock(InvitationRepository::class.java),
            rcaCaseRepository = mock(RcaCaseRepository::class.java),
            tutorialCaseCreationService = mock(TutorialRcaCaseCreationService::class.java),
        )
        return RegisterController::class.java.getDeclaredMethod(
            "matchesInvitationHash",
            String::class.java,
            String::class.java,
        ).apply {
            isAccessible = true
        }.invoke(controller, rawHash, providedHash) as Boolean
    }

    private fun hashInvitation(value: String, algorithm: String): String {
        val digestHex = MessageDigest.getInstance(algorithm)
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))
    }
}
