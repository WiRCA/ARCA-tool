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
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.TutorialRcaCaseCreationService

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
        if (!InvitationToken.matches(invitation.hash, inviteHash)) {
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
            model.addAttribute("error", "register.invalidForm")
            return "RegisterController/registerUser"
        }

        val email = normalizeEmail(form.email)
        val trimmedName = form.name.trim()
        val password = form.password
        val passwordConfirmation = form.passwordConfirmation

        val invitation = form.invitationId?.let { invitationRepository.findById(it).orElse(null) }

        if (form.invitationId != null && invitation == null) {
            model.addAttribute("error", "register.invalidInvitation")
            return "RegisterController/registerUser"
        }

        if (invitation != null && !InvitationToken.matches(invitation.hash, form.inviteHash)) {
            model.addAttribute("error", "register.invalidInvitation")
            return "RegisterController/registerUser"
        }

        when {
            email.isBlank() -> {
                model.addAttribute("error", "register.emailRequired")
                return "RegisterController/registerUser"
            }
            invitation != null && normalizeEmail(invitation.email) != email -> {
                model.addAttribute("error", "register.invitationEmailMismatch")
                return "RegisterController/registerUser"
            }
            userRepository.findByEmail(email).isPresent -> {
                model.addAttribute("error", "register.emailExists")
                return "RegisterController/registerUser"
            }
            // Otherwise anybody could take the address of an invited person, whose link would then stop working.
            invitation == null && isInvited(email) -> {
                model.addAttribute("error", "register.useInvitation")
                return "RegisterController/registerUser"
            }
            password.isBlank() -> {
                model.addAttribute("error", "register.passwordRequired")
                return "RegisterController/registerUser"
            }
            password != passwordConfirmation -> {
                model.addAttribute("error", "register.passwordsDidNotMatch")
                return "RegisterController/registerUser"
            }
        }

        val user = User(
            email = email,
            name = trimmedName.ifBlank { email.substringBefore('@').ifBlank { email } },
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
            ?.let { rcaCaseRepository.findWithoutCauses(it)?.URLHash }
        if (invitedCaseHash != null) {
            return "redirect:/$invitedCaseHash"
        }

        return "redirect:/user"
    }

    /** An invitation without cases has been withdrawn, or its mail could not be sent. */
    private fun isInvited(email: String): Boolean =
        invitationRepository.findByEmail(email).map { it.caseIds.isNotEmpty() }.orElse(false)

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
}
