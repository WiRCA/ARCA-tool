package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap
import org.wirca.arca.user.Invitation
import org.wirca.arca.user.InvitationRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class RcaCaseSharingTest {

    @Test
    fun `inviting an existing user grants access`() {
        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val invitationRepository = mock(InvitationRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, invitationRepository)

        val email = "existing@example.com"
        val rcaCase = RcaCase(
            id = 42L,
            caseName = "Shared case",
            URLHash = "case-hash",
            caseTypeValue = RcaCaseType.OTHER,
            companySizeValue = CompanySize.MORE,
            description = "Case for sharing",
            caseGoals = "Goal",
            companyName = "Example Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 7L,
        )
        val user = User(
            email = email,
            name = "Existing User",
            password = "secret",
            caseIds = sortedSetOf(),
        )

        `when`(rcaCaseRepository.findById(42L)).thenReturn(rcaCase)
        `when`(userRepository.findByEmail(email)).thenReturn(Optional.of(user))

        val result = controller.inviteUser(42L, email, RedirectAttributesModelMap())

        assertEquals("redirect:/rcacases/42", result)
        assertTrue(user.caseIds.contains(42L))
        verify(userRepository).save(user)
    }

    @Test
    fun `inviting a new user creates an invitation`() {
        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val invitationRepository = mock(InvitationRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, invitationRepository)

        val email = "invited@example.com"
        val rcaCase = RcaCase(
            id = 84L,
            caseName = "Invited case",
            URLHash = "another-hash",
            caseTypeValue = RcaCaseType.SOFT,
            companySizeValue = CompanySize.TEN,
            description = "Case invited to new user",
            caseGoals = "Goal",
            companyName = "Invited Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 9L,
        )
        val invitation = Invitation(email = email)

        `when`(rcaCaseRepository.findById(84L)).thenReturn(rcaCase)
        `when`(userRepository.findByEmail(email)).thenReturn(Optional.empty())
        `when`(invitationRepository.findByEmail(email)).thenReturn(Optional.of(invitation))

        val result = controller.inviteUser(84L, email, RedirectAttributesModelMap())

        assertEquals("redirect:/rcacases/84", result)
        assertTrue(invitation.caseIds.contains(84L))
        verify(invitationRepository).save(invitation)
    }
}
