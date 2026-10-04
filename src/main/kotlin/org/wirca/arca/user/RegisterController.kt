package org.wirca.arca.user

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.transaction.annotation.Transactional
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import java.security.MessageDigest
import java.util.Base64

@Controller
class RegisterController(
    private val userRepository: UserRepository,
    private val invitationRepository: InvitationRepository,
) {

    @GetMapping("/register")
    fun showRegisterForm(request: HttpServletRequest, model: Model): String {
        request.getSession(false)?.setAttribute("activePage", "index")
        model.addAttribute("form", UserRegistrationForm())
        return "RegisterController/registerUser"
    }

    @GetMapping(
        "/register/{invitationId}/{rcaCaseId}/{inviteHash}",
        "/invitation/{invitationId}/{rcaCaseId}/{inviteHash}",
    )
    fun showInviteRegistration(
        @PathVariable invitationId: Long,
        @PathVariable rcaCaseId: Long,
        @PathVariable inviteHash: String,
        request: HttpServletRequest,
        model: Model,
    ): String {
        val invitation = invitationRepository.findById(invitationId).orElse(null) ?: return "redirect:/register"
        if (!matchesInvitationHash(invitation.hash, inviteHash)) {
            return "redirect:/register"
        }

        request.getSession(false)?.setAttribute("activePage", "index")
        model.addAttribute(
            "form",
            UserRegistrationForm(
                email = invitation.email,
                invitationId = invitation.id,
                rcaCaseId = rcaCaseId,
                inviteHash = inviteHash,
            )
        )
        return "RegisterController/registerUser"
    }

    @PostMapping("/register")
    @Transactional(transactionManager = "userTransactionManager")
    fun register(
        @ModelAttribute("form") form: UserRegistrationForm,
        model: Model,
    ): String {
        val trimmedEmail = form.email.trim()
        val trimmedName = form.name.trim()
        val password = form.password
        val passwordConfirmation = form.passwordConfirmation

        val invitation = form.invitationId?.let { invitationRepository.findById(it).orElse(null) }

        if (invitation != null && form.inviteHash.isNotBlank() && !matchesInvitationHash(invitation.hash, form.inviteHash)) {
            model.addAttribute("error", "The invitation link is invalid.")
            return "RegisterController/registerUser"
        }

        when {
            trimmedEmail.isBlank() -> {
                model.addAttribute("error", "Email is required.")
                return "RegisterController/registerUser"
            }
            invitation != null && invitation.email != trimmedEmail -> {
                model.addAttribute("error", "The invitation email does not match the registration email.")
                return "RegisterController/registerUser"
            }
            userRepository.findByEmail(trimmedEmail).isPresent -> {
                model.addAttribute("error", "A user with this email already exists.")
                return "RegisterController/registerUser"
            }
            password.isBlank() -> {
                model.addAttribute("error", "Password is required.")
                return "RegisterController/registerUser"
            }
            password != passwordConfirmation -> {
                model.addAttribute("error", "Passwords do not match.")
                return "RegisterController/registerUser"
            }
        }

        val user = User(
            email = trimmedEmail,
            name = trimmedName.ifBlank { trimmedEmail.substringBefore('@').ifBlank { trimmedEmail } },
            password = password,
            caseIds = sortedSetOf()
        )

        if (invitation != null) {
            invitation.caseIds.forEach(user::addRcaCase)
        }

        userRepository.save(user)
        if (invitation != null) {
            invitationRepository.delete(invitation)
        }

        if (form.rcaCaseId != null && user.caseIds.contains(form.rcaCaseId)) {
            return "redirect:/rcacases/${form.rcaCaseId}"
        }

        model.addAttribute("success", "Registration successful. Please sign in.")
        return "RegisterController/registerUser"
    }

    private fun matchesInvitationHash(invitationHash: String, providedHash: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(invitationHash.toByteArray(Charsets.UTF_8))
        val digestHex = hashBytes.joinToString("") { "%02x".format(it) }
        val base64 = Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))
        return base64 == providedHash
    }
}
