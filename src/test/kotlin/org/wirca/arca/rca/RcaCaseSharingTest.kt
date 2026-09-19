package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.server.ResponseStatusException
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
        val owner = User(
            id = 7L,
            email = "owner@example.com",
            name = "Owner",
            password = "secret",
            caseIds = sortedSetOf(),
        )
        val user = User(
            email = email,
            name = "Existing User",
            password = "secret",
            caseIds = sortedSetOf(),
        )

        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            owner.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        `when`(rcaCaseRepository.findById(42L)).thenReturn(rcaCase)
        `when`(userRepository.findByEmail(owner.email)).thenReturn(Optional.of(owner))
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
        val owner = User(
            id = 9L,
            email = "owner@example.com",
            name = "Owner",
            password = "secret",
            caseIds = sortedSetOf(),
        )

        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            owner.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        `when`(rcaCaseRepository.findById(84L)).thenReturn(rcaCase)
        `when`(userRepository.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        `when`(userRepository.findByEmail(email)).thenReturn(Optional.empty())
        `when`(invitationRepository.findByEmail(email)).thenReturn(Optional.of(invitation))

        val result = controller.inviteUser(84L, email, RedirectAttributesModelMap())

        assertEquals("redirect:/rcacases/84", result)
        assertTrue(invitation.caseIds.contains(84L))
        verify(invitationRepository).save(invitation)
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `inviting a case without authentication is rejected`() {
        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val invitationRepository = mock(InvitationRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, invitationRepository)

        val rcaCase = RcaCase(
            id = 77L,
            caseName = "Protected case",
            URLHash = "protected-hash",
            caseTypeValue = RcaCaseType.OTHER,
            companySizeValue = CompanySize.MORE,
            description = "Protected",
            caseGoals = "Goal",
            companyName = "Protected Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 15L,
        )

        SecurityContextHolder.clearContext()
        `when`(rcaCaseRepository.findById(77L)).thenReturn(rcaCase)

        val exception = assertThrows(ResponseStatusException::class.java) {
            controller.inviteUser(77L, "friend@example.com", RedirectAttributesModelMap())
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.statusCode)
    }

    @Test
    fun `non-owner cannot invite users to a case`() {
        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val invitationRepository = mock(InvitationRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, invitationRepository)

        val rcaCase = RcaCase(
            id = 88L,
            caseName = "Shared case",
            URLHash = "member-hash",
            caseTypeValue = RcaCaseType.SOFT,
            companySizeValue = CompanySize.TEN,
            description = "Case",
            caseGoals = "Goal",
            companyName = "Shared Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 8L,
        )
        val member = User(
            id = 99L,
            email = "member@example.com",
            name = "Member",
            password = "secret",
            caseIds = sortedSetOf(),
        )

        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            member.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        `when`(rcaCaseRepository.findById(88L)).thenReturn(rcaCase)
        `when`(userRepository.findByEmail(member.email)).thenReturn(Optional.of(member))

        val exception = assertThrows(ResponseStatusException::class.java) {
            controller.inviteUser(88L, "invitee@example.com", RedirectAttributesModelMap())
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.statusCode)
        SecurityContextHolder.clearContext()
    }
}
