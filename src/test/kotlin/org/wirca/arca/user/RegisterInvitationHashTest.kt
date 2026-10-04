package org.wirca.arca.user

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.rca.TutorialRcaCaseCreationService
import java.security.MessageDigest
import java.util.Base64

class RegisterInvitationHashTest {

    @Test
    fun `sha256 invitation hash format matches the new encoding`() {
        val rawHash = "ABCDEF1234"
        val digestHex = MessageDigest.getInstance("SHA-256")
            .digest(rawHash.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val encoded = Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))

        val controller = RegisterController(
            userRepository = mock(UserRepository::class.java),
            invitationRepository = mock(InvitationRepository::class.java),
            rcaCaseRepository = mock(RcaCaseRepository::class.java),
            tutorialCaseCreationService = mock(TutorialRcaCaseCreationService::class.java),
        )

        val result = RegisterController::class.java.getDeclaredMethod(
            "matchesInvitationHash",
            String::class.java,
            String::class.java,
        ).apply {
            isAccessible = true
        }.invoke(controller, rawHash, encoded) as Boolean

        assertTrue(result)
    }
}
