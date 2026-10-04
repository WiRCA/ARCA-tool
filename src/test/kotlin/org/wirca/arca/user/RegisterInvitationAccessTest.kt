package org.wirca.arca.user

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.ui.ExtendedModelMap
import org.springframework.web.bind.annotation.GetMapping
import java.security.MessageDigest
import java.util.Base64
import java.util.Optional

class RegisterInvitationAccessTest {
    @Test
    fun `legacy invitation URL remains mapped`() {
        val mappings = RegisterController::class.java
            .getMethod(
                "showInviteRegistration",
                Long::class.javaPrimitiveType,
                Long::class.javaPrimitiveType,
                String::class.java,
                jakarta.servlet.http.HttpServletRequest::class.java,
                org.springframework.ui.Model::class.java,
            )
            .getAnnotation(GetMapping::class.java)
            .value

        assertTrue(mappings.contains("/invitation/{invitationId}/{rcaCaseId}/{inviteHash}"))
    }

    @Test
    fun `register transfers invited case access before consuming invitation`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val controller = RegisterController(users, invitations)
        val invitation = Invitation(id = 4L, hash = "A1B2C3D4E5", email = "invitee@example.com")
        invitation.addCase(15L)
        invitation.addCase(21L)
        `when`(invitations.findById(4L)).thenReturn(Optional.of(invitation))
        `when`(users.findByEmail("invitee@example.com")).thenReturn(Optional.empty())

        val result = controller.register(
            UserRegistrationForm(
                email = "invitee@example.com",
                name = "Invitee",
                password = "password",
                passwordConfirmation = "password",
                invitationId = 4L,
                rcaCaseId = 21L,
                inviteHash = hashInvitation(invitation.hash),
            ),
            ExtendedModelMap(),
        )

        val userCaptor = ArgumentCaptor.forClass(User::class.java)
        verify(users).save(userCaptor.capture())
        assertEquals(listOf(15L, 21L), userCaptor.value.caseIds.toList())
        verify(invitations).delete(invitation)
        assertEquals("redirect:/rcacases/21", result)
    }

    @Test
    fun `registration does not consume invitation when hash is invalid`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val invitation = Invitation(id = 5L, hash = "A1B2C3D4E5", email = "invitee@example.com")
        invitation.addCase(15L)
        `when`(invitations.findById(5L)).thenReturn(Optional.of(invitation))

        val model = ExtendedModelMap()
        val result = RegisterController(users, invitations).register(
            UserRegistrationForm(
                email = "invitee@example.com",
                password = "password",
                passwordConfirmation = "password",
                invitationId = 5L,
                inviteHash = "invalid",
            ),
            model,
        )

        assertEquals("RegisterController/registerUser", result)
        assertTrue(model.containsAttribute("error"))
        verify(invitations, org.mockito.Mockito.never()).delete(invitation)
        verify(users, org.mockito.Mockito.never()).save(org.mockito.ArgumentMatchers.any(User::class.java))
    }

    private fun hashInvitation(value: String): String {
        val digestHex = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))
    }
}
