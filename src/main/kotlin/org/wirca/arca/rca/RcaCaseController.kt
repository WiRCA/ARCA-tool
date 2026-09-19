package org.wirca.arca.rca

import jakarta.servlet.http.HttpServletRequest
import java.time.LocalDateTime
import java.util.UUID
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.springframework.web.servlet.mvc.support.RedirectAttributes
import org.wirca.arca.user.Invitation
import org.wirca.arca.user.InvitationRepository
import org.wirca.arca.user.UserRepository

@Controller
@RequestMapping("/rcacases")
class RcaCaseController(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val invitationRepository: InvitationRepository,
) {

    @GetMapping
    fun index(request: HttpServletRequest, model: Model): String {
        request.session?.setAttribute("activePage", "index")
        model.addAttribute("cases", repository.findAll())
        return "RcaCaseController/index"
    }

    @GetMapping("/{rcaCaseId}")
    fun show(@PathVariable rcaCaseId: Long, model: Model): String {
        val rcaCase = repository.findById(rcaCaseId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")

        if (!canAccessCase(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }

        model.addAttribute("rcaCase", rcaCase)
        model.addAttribute("canManageCase", canManageCase(rcaCase))
        return "RcaCaseController/show"
    }

    @GetMapping("/{rcaCaseId}/edit")
    fun edit(@PathVariable rcaCaseId: Long, model: Model): String {
        val rcaCase = repository.findById(rcaCaseId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")

        if (!canAccessCase(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }

        model.addAttribute("rcaCase", rcaCase)
        model.addAttribute("canManageCase", canManageCase(rcaCase))
        model.addAttribute(
            "form",
            RcaCaseForm(
                caseName = rcaCase.caseName,
                description = rcaCase.description,
                companyName = rcaCase.companyName,
                caseGoals = rcaCase.caseGoals ?: "",
                companyProducts = rcaCase.companyProducts,
                caseType = rcaCase.caseTypeValue,
                companySize = rcaCase.companySizeValue,
                isCasePublic = rcaCase.isCasePublic,
            )
        )
        return "RcaCaseController/edit"
    }

    @PostMapping("/{rcaCaseId}/edit")
    fun updateCase(
        @PathVariable rcaCaseId: Long,
        @ModelAttribute("form") form: RcaCaseForm,
        model: Model,
    ): String {
        val current = repository.findById(rcaCaseId) ?: return "redirect:/rcacases"
        if (!canAccessCase(current)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }

        val trimmedName = form.caseName.trim()
        if (trimmedName.isBlank()) {
            model.addAttribute("rcaCase", current)
            model.addAttribute("error", "Case name is required.")
            return "RcaCaseController/edit"
        }

        current.caseName = trimmedName
        current.caseTypeValue = form.caseType ?: RcaCaseType.OTHER
        current.companySizeValue = form.companySize ?: CompanySize.MORE
        current.caseGoals = form.caseGoals ?: ""
        current.description = form.description ?: ""
        current.companyName = form.companyName ?: ""
        current.companyProducts = form.companyProducts ?: ""
        current.isCasePublic = form.isCasePublic
        current.updated = LocalDateTime.now()

        repository.update(current)
        return "redirect:/rcacases/$rcaCaseId"
    }

    @GetMapping("/new")
    fun newCase(request: HttpServletRequest, model: Model): String {
        request.session?.setAttribute("activePage", "index")
        model.addAttribute("form", RcaCaseForm())
        return "RcaCaseController/create"
    }

    @PostMapping("/new")
    fun createCase(
        @ModelAttribute("form") form: RcaCaseForm,
        model: Model,
    ): String {
        val trimmedName = form.caseName.trim()
        if (trimmedName.isBlank()) {
            model.addAttribute("error", "Case name is required.")
            return "RcaCaseController/create"
        }

        val creator = requireCurrentUser()
        val now = LocalDateTime.now()
        val case = RcaCase(
            caseName = trimmedName,
            URLHash = UUID.randomUUID().toString(),
            caseTypeValue = form.caseType ?: RcaCaseType.OTHER,
            companySizeValue = form.companySize ?: CompanySize.MORE,
            caseGoals = form.caseGoals ?: "",
            description = form.description ?: "",
            companyName = form.companyName ?: "",
            companyProducts = form.companyProducts ?: "",
            isCasePublic = form.isCasePublic,
            ownerId = creator.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user has no id"),
            problem = null,
            causes = linkedSetOf(),
            created = now,
            updated = now,
        )

        repository.save(case)
        if (case.id != null && !creator.caseIds.contains(case.id)) {
            creator.caseIds.add(case.id!!)
            userRepository.save(creator)
        }
        return "redirect:/rcacases"
    }

    @PostMapping("/{rcaCaseId}/invite")
    fun inviteUser(
        @PathVariable rcaCaseId: Long,
        @RequestParam("email") invitedEmail: String,
        redirectAttributes: RedirectAttributes,
    ): String {
        val rcaCase = repository.findById(rcaCaseId) ?: return "redirect:/rcacases"

        requireCurrentUser()
        if (!canManageCase(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to share this RCA case")
        }

        val normalizedEmail = invitedEmail.trim()
        if (normalizedEmail.isBlank() || !normalizedEmail.contains('@')) {
            redirectAttributes.addFlashAttribute("error", "A valid email address is required.")
            return "redirect:/rcacases/$rcaCaseId"
        }

        val invitedUser = userRepository.findByEmail(normalizedEmail).orElse(null)
        if (invitedUser != null) {
            if (!invitedUser.caseIds.contains(rcaCase.id)) {
                invitedUser.caseIds.add(rcaCase.id!!)
                userRepository.save(invitedUser)
            }
            redirectAttributes.addFlashAttribute("success", "${normalizedEmail} now has access to this case.")
        } else {
            val invitation = invitationRepository.findByEmail(normalizedEmail)
                .orElseGet { Invitation(email = normalizedEmail) }
            invitation.caseIds.add(rcaCase.id!!)
            invitationRepository.save(invitation)
            redirectAttributes.addFlashAttribute("success", "An invitation was created for ${normalizedEmail}.")
        }

        return "redirect:/rcacases/$rcaCaseId"
    }

    private fun canAccessCase(rcaCase: RcaCase): Boolean {
        if (rcaCase.isCasePublic) {
            return true
        }

        val authenticatedUser = currentUser() ?: return false
        return authenticatedUser.caseIds.contains(rcaCase.id) || authenticatedUser.id == rcaCase.ownerId
    }

    private fun canManageCase(rcaCase: RcaCase): Boolean {
        val authenticatedUser = currentUser() ?: return false
        return authenticatedUser.id == rcaCase.ownerId || authenticatedUser.caseIds.contains(rcaCase.id)
    }

    private fun requireCurrentUser(): org.wirca.arca.user.User {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required to perform this action")
        }

        return userRepository.findByEmail(authentication.name)
            .orElseThrow { ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found") }
    }

    private fun currentUser(): org.wirca.arca.user.User? {
        val authenticatedUserName = SecurityContextHolder.getContext().authentication?.name ?: return null
        return userRepository.findByEmail(authenticatedUserName).orElse(null)
    }

    @GetMapping("/{rcaCaseId}/health")
    @ResponseBody
    fun health(@PathVariable rcaCaseId: Long): Map<String, Any> =
        mapOf("status" to "ok", "rcaCaseId" to rcaCaseId)
}
