package org.wirca.arca.user

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.`when`
import org.springframework.ui.ExtendedModelMap
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.bind.annotation.GetMapping
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.TutorialRcaCaseCreationService
import java.security.MessageDigest
import java.util.Base64
import java.util.Optional

class RegisterInvitationAccessTest {
    @AfterEach
    fun clearSecurityContext() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext()
    }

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
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        val controller = RegisterController(users, invitations, cases, tutorialCases)
        val invitation = Invitation(id = 4L, hash = "A1B2C3D4E5", email = "invitee@example.com")
        invitation.addCase(15L)
        invitation.addCase(21L)
        `when`(invitations.findById(4L)).thenReturn(Optional.of(invitation))
        `when`(users.findByEmail("invitee@example.com")).thenReturn(Optional.empty())
        `when`(cases.findWithoutCauses(21L)).thenReturn(RcaCase(id = 21L, URLHash = "invited-case"))

        val request = MockHttpServletRequest()
        val response = MockHttpServletResponse()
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
            request,
            response,
        )

        assertEquals(1, mockingDetails(users).invocations.count { it.method.name == "save" })
        val savedUser = mockingDetails(users).invocations
            .single { it.method.name == "save" }
            .arguments[0] as User
        assertEquals(listOf(15L, 21L), savedUser.caseIds.toList())
        assertEquals(1, mockingDetails(invitations).invocations.count { it.method.name == "delete" })
        assertEquals(1, mockingDetails(tutorialCases).invocations.count { it.method.name == "createFor" })
        assertEquals(
            "invitee@example.com",
            mockingDetails(tutorialCases).invocations.single { it.method.name == "createFor" }.arguments[0].let { it as User }.email,
        )
        assertEquals("redirect:/invited-case", result)
        assertEquals("invitee@example.com", request.getSession(false)?.getAttribute("SPRING_SECURITY_CONTEXT")
            ?.let { it as org.springframework.security.core.context.SecurityContext }
            ?.authentication?.name)
    }

    @Test
    fun `registration accepts a legacy sha1 invitation hash`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        val invitation = Invitation(id = 7L, hash = "A1B2C3D4E5", email = "invitee@example.com")
        invitation.addCase(15L)
        `when`(invitations.findById(7L)).thenReturn(Optional.of(invitation))
        `when`(users.findByEmail("invitee@example.com")).thenReturn(Optional.empty())

        val result = RegisterController(users, invitations, cases, tutorialCases).register(
            UserRegistrationForm(
                email = "invitee@example.com",
                password = "password",
                passwordConfirmation = "password",
                invitationId = 7L,
                inviteHash = hashInvitation(invitation.hash, "SHA-1"),
            ),
            ExtendedModelMap(),
            MockHttpServletRequest(),
            MockHttpServletResponse(),
        )

        assertEquals("redirect:/user", result)
        assertEquals(1, mockingDetails(users).invocations.count { it.method.name == "save" })
        val savedUser = mockingDetails(users).invocations
            .single { it.method.name == "save" }
            .arguments[0] as User
        assertEquals(listOf(15L), savedUser.caseIds.toList())
        assertEquals(1, mockingDetails(invitations).invocations.count { it.method.name == "delete" })
    }

    @Test
    fun `successful registration generates tutorial and establishes a login session`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        `when`(users.findByEmail("new@example.com")).thenReturn(Optional.empty())
        val request = MockHttpServletRequest()
        request.addParameter("name", "New User")
        request.addParameter("email", "new@example.com")
        request.addParameter("password", "password")
        request.addParameter("passwordConfirmation", "password")
        request.getSession(true)
        val response = MockHttpServletResponse()

        val result = RegisterController(users, invitations, cases, tutorialCases).register(
            UserRegistrationForm(),
            ExtendedModelMap(),
            request,
            response,
        )

        assertEquals("redirect:/user", result)
        assertEquals(
            "new@example.com",
            mockingDetails(tutorialCases).invocations.single { it.method.name == "createFor" }.arguments[0].let { it as User }.email,
        )
        val savedUser = mockingDetails(users).invocations.single { it.method.name == "save" }.arguments[0] as User
        assertTrue(savedUser.password != "password")
        assertEquals(
            "new@example.com",
            (request.getSession(false)?.getAttribute("SPRING_SECURITY_CONTEXT") as org.springframework.security.core.context.SecurityContext)
                .authentication?.name,
        )
    }

    @Test
    fun `registration maps legacy fields for an uninvited account`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        `when`(users.findByEmail("legacy@example.com")).thenReturn(Optional.empty())
        val request = MockHttpServletRequest()
        request.addParameter("user.name", "Legacy User")
        request.addParameter("user.email", "legacy@example.com")
        request.addParameter("user.password", "password")
        request.addParameter("password2", "password")

        val result = RegisterController(users, invitations, cases, tutorialCases).register(
            UserRegistrationForm(),
            ExtendedModelMap(),
            request,
            MockHttpServletResponse(),
        )

        assertEquals("redirect:/user", result)
        val savedUser = mockingDetails(users).invocations
            .single { it.method.name == "save" }
            .arguments[0] as User
        assertEquals("Legacy User", savedUser.name)
        assertEquals("legacy@example.com", savedUser.email)
        assertTrue(savedUser.password != "password")
        assertEquals(1, mockingDetails(tutorialCases).invocations.count { it.method.name == "createFor" })
        assertTrue(mockingDetails(invitations).invocations.none { it.method.name == "delete" })
    }

    @Test
    fun `legacy registration fields bind through the Spring MVC endpoint`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        `when`(users.findByEmail("legacy@example.com")).thenReturn(Optional.empty())
        val mvc = MockMvcBuilders.standaloneSetup(
            RegisterController(users, invitations, cases, tutorialCases),
        ).build()

        mvc.perform(
            post("/register")
                .param("user.name", "Legacy User")
                .param("user.email", "legacy@example.com")
                .param("user.password", "password")
                .param("password2", "password"),
        )
            .andExpect(status().is3xxRedirection)
            .andExpect(redirectedUrl("/user"))

        val savedUser = mockingDetails(users).invocations
            .single { it.method.name == "save" }
            .arguments[0] as User
        assertEquals("Legacy User", savedUser.name)
        assertEquals("legacy@example.com", savedUser.email)
    }

    @Test
    fun `registration rejects conflicting and repeated compatible fields`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        val controller = RegisterController(users, invitations, cases, tutorialCases)
        val conflictingRequest = MockHttpServletRequest()
        conflictingRequest.addParameter("name", "Current User")
        conflictingRequest.addParameter("user.name", "Legacy User")

        val conflictingResult = controller.register(
            UserRegistrationForm(),
            ExtendedModelMap(),
            conflictingRequest,
            MockHttpServletResponse(),
        )

        assertEquals("RegisterController/registerUser", conflictingResult)
        assertTrue(mockingDetails(users).invocations.none { it.method.name == "save" })

        val repeatedRequest = MockHttpServletRequest()
        repeatedRequest.addParameter("user.name", "Legacy User", "Legacy User")
        val repeatedResult = controller.register(
            UserRegistrationForm(),
            ExtendedModelMap(),
            repeatedRequest,
            MockHttpServletResponse(),
        )

        assertEquals("RegisterController/registerUser", repeatedResult)
        assertTrue(mockingDetails(users).invocations.none { it.method.name == "save" })
        assertTrue(mockingDetails(tutorialCases).invocations.none { it.method.name == "createFor" })
    }

    @Test
    fun `registration rejects password confirmation mismatch without saving`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        val model = ExtendedModelMap()

        val result = RegisterController(users, invitations, cases, tutorialCases).register(
            UserRegistrationForm(
                email = "new@example.com",
                password = "password",
                passwordConfirmation = "different",
            ),
            model,
            MockHttpServletRequest(),
            MockHttpServletResponse(),
        )

        assertEquals("RegisterController/registerUser", result)
        assertEquals("register.passwordsDidNotMatch", model.getAttribute("error"))
        assertTrue(mockingDetails(users).invocations.none { it.method.name == "save" })
        assertTrue(mockingDetails(tutorialCases).invocations.none { it.method.name == "createFor" })
    }

    @Test
    fun `registration does not consume invitation when hash is invalid`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        val invitation = Invitation(id = 5L, hash = "A1B2C3D4E5", email = "invitee@example.com")
        invitation.addCase(15L)
        `when`(invitations.findById(5L)).thenReturn(Optional.of(invitation))

        val model = ExtendedModelMap()
        val result = RegisterController(users, invitations, cases, tutorialCases).register(
            UserRegistrationForm(
                email = "invitee@example.com",
                password = "password",
                passwordConfirmation = "password",
                invitationId = 5L,
                inviteHash = "invalid",
            ),
            model,
            MockHttpServletRequest(),
            MockHttpServletResponse(),
        )

        assertEquals("RegisterController/registerUser", result)
        assertTrue(model.containsAttribute("error"))
        assertTrue(mockingDetails(invitations).invocations.none { it.method.name == "delete" })
        assertTrue(mockingDetails(users).invocations.none { it.method.name == "save" })
        assertTrue(mockingDetails(tutorialCases).invocations.none { it.method.name == "createFor" })
    }

    @Test
    fun `registration rejects invitation when hash is missing`() {
        val users = mock(UserRepository::class.java)
        val invitations = mock(InvitationRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val tutorialCases = mock(TutorialRcaCaseCreationService::class.java)
        val invitation = Invitation(id = 6L, hash = "A1B2C3D4E5", email = "invitee@example.com")
        invitation.addCase(15L)
        `when`(invitations.findById(6L)).thenReturn(Optional.of(invitation))

        val model = ExtendedModelMap()
        val request = MockHttpServletRequest()
        request.addParameter("user.email", "invitee@example.com")
        request.addParameter("user.password", "password")
        request.addParameter("password2", "password")
        request.addParameter("invitationId", "6")
        request.addParameter("rcaCaseId", "15")
        val result = RegisterController(users, invitations, cases, tutorialCases).register(
            UserRegistrationForm(),
            model,
            request,
            MockHttpServletResponse(),
        )

        assertEquals("RegisterController/registerUser", result)
        assertTrue(model.containsAttribute("error"))
        assertTrue(mockingDetails(invitations).invocations.none { it.method.name == "delete" })
        assertTrue(mockingDetails(users).invocations.none { it.method.name == "save" })
        assertTrue(mockingDetails(tutorialCases).invocations.none { it.method.name == "createFor" })
    }

    private fun hashInvitation(value: String, algorithm: String = "SHA-256"): String {
        val digestHex = MessageDigest.getInstance(algorithm)
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))
    }
}
