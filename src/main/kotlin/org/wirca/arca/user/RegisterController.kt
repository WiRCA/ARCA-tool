package org.wirca.arca.user

import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.core.userdetails.User as SpringSecurityUser
import org.springframework.stereotype.Controller
import org.springframework.transaction.annotation.Transactional
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.wirca.arca.rca.TutorialRcaCaseCreationService
import org.wirca.arca.rca.RcaCaseRepository
import java.security.MessageDigest
import java.util.Base64

@Controller
class RegisterController(
    private val userRepository: UserRepository,
    private val invitationRepository: InvitationRepository,
    private val rcaCaseRepository: RcaCaseRepository,
    private val tutorialCaseCreationService: TutorialRcaCaseCreationService,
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
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): String {
        if (!adaptRegistrationParameters(form, request)) {
            model.addAttribute("error", "The registration form contains conflicting or invalid fields.")
            return "RegisterController/registerUser"
        }

        val trimmedEmail = form.email.trim()
        val trimmedName = form.name.trim()
        val password = form.password
        val passwordConfirmation = form.passwordConfirmation

        val invitation = form.invitationId?.let { invitationRepository.findById(it).orElse(null) }

        if (form.invitationId != null && invitation == null) {
            model.addAttribute("error", "The invitation link is invalid.")
            return "RegisterController/registerUser"
        }

        if (invitation != null && !matchesInvitationHash(invitation.hash, form.inviteHash)) {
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
        user.changePassword(password)

        if (invitation != null) {
            invitation.caseIds.forEach(user::addRcaCase)
        }

        userRepository.save(user)
        if (invitation != null) {
            invitationRepository.delete(invitation)
        }

        tutorialCaseCreationService.createFor(user)
        authenticateNewUser(user, request, response)

        val invitedCaseHash = form.rcaCaseId
            ?.takeIf(user.caseIds::contains)
            ?.let { rcaCaseRepository.findById(it)?.URLHash }
        if (invitedCaseHash != null) {
            return "redirect:/$invitedCaseHash"
        }

        return "redirect:/user"
    }

    private fun adaptRegistrationParameters(form: UserRegistrationForm, request: HttpServletRequest): Boolean {
        fun values(name: String): List<String>? =
            request.getParameterValues(name)?.toList()

        fun oneValue(name: String): String? {
            val values = values(name) ?: return null
            if (values.size != 1) {
                throw IllegalArgumentException("Expected one value for $name")
            }
            return values.single()
        }

        fun compatibleValue(currentName: String, legacyName: String): String? {
            val current = oneValue(currentName)
            val legacy = oneValue(legacyName)
            if (current != null && legacy != null && current != legacy) {
                throw IllegalArgumentException("Conflicting values for $currentName")
            }
            return current ?: legacy
        }

        return try {
            compatibleValue("name", "user.name")?.let { form.name = it }
            compatibleValue("email", "user.email")?.let { form.email = it }
            compatibleValue("password", "user.password")?.let { form.password = it }
            compatibleValue("passwordConfirmation", "password2")?.let { form.passwordConfirmation = it }

            oneValue("inviteHash")?.let { form.inviteHash = it }
            oneValue("invitationId")?.let { raw ->
                form.invitationId = raw.takeIf(String::isNotBlank)?.toLongOrNull()
                    ?: if (raw.isBlank()) null else return false
            }
            oneValue("rcaCaseId")?.let { raw ->
                form.rcaCaseId = raw.takeIf(String::isNotBlank)?.toLongOrNull()
                    ?: if (raw.isBlank()) null else return false
            }
            true
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun authenticateNewUser(user: User, request: HttpServletRequest, response: HttpServletResponse) {
        if (request.getSession(false) != null) {
            request.changeSessionId()
        }
        val principal = SpringSecurityUser.withUsername(user.email)
            .password(user.password)
            .authorities(SimpleGrantedAuthority("ROLE_USER"))
            .build()
        val authentication = UsernamePasswordAuthenticationToken(
            principal,
            null,
            principal.authorities,
        )
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = authentication
        SecurityContextHolder.setContext(context)
        HttpSessionSecurityContextRepository().saveContext(context, request, response)
    }

    private fun matchesInvitationHash(invitationHash: String, providedHash: String): Boolean {
        if (providedHash.isBlank()) {
            return false
        }

        val providedBytes = providedHash.toByteArray(Charsets.UTF_8)
        val sha256Matches = MessageDigest.isEqual(
            encodeInvitationDigest(invitationHash, "SHA-256"),
            providedBytes,
        )
        val sha1Matches = MessageDigest.isEqual(
            encodeInvitationDigest(invitationHash, "SHA-1"),
            providedBytes,
        )
        return sha256Matches || sha1Matches
    }

    private fun encodeInvitationDigest(invitationHash: String, algorithm: String): ByteArray {
        val digestHex = MessageDigest.getInstance(algorithm)
            .digest(invitationHash.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Base64.getEncoder().encode(digestHex.toByteArray(Charsets.UTF_8))
    }
}
