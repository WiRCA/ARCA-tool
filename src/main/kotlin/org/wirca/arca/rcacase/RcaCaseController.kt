package org.wirca.arca.rcacase

import jakarta.servlet.http.HttpServletRequest
import java.time.LocalDateTime
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

/** Creating a case and editing its details. The case page itself is in `casepage`. */
@Controller
@RequestMapping("/cases")
class RcaCaseController(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val creationService: RcaCaseCreationService,
) {
    @GetMapping("/{urlHash}/edit")
    fun edit(@PathVariable urlHash: String, model: Model): String {
        val rcaCase = findCase(urlHash)
        val user = requireMember(rcaCase)
        val form = RcaCaseForm(
            caseName = rcaCase.caseName,
            description = rcaCase.description,
            companyName = rcaCase.companyName,
            caseGoals = rcaCase.caseGoals,
            companyProducts = rcaCase.companyProducts,
            isMultinational = rcaCase.isMultinational,
            caseType = rcaCase.caseTypeValue,
            companySize = rcaCase.companySizeValue,
            isCasePublic = rcaCase.isCasePublic,
            anonymousEditing = rcaCase.anonymousEditing,
        )
        return editView(rcaCase, user, form, model)
    }

    @PostMapping("/{urlHash}")
    fun updateCase(
        @PathVariable urlHash: String,
        @ModelAttribute("form") form: RcaCaseForm,
        model: Model,
    ): String {
        val rcaCase = findCase(urlHash)
        val user = requireMember(rcaCase)
        if (!isValid(form, model)) {
            return editView(rcaCase, user, form, model)
        }

        rcaCase.caseName = form.caseName.trim()
        rcaCase.caseTypeValue = form.caseType ?: RcaCaseType.OTHER
        rcaCase.companySizeValue = form.companySize ?: CompanySize.MORE
        rcaCase.caseGoals = form.caseGoals
        rcaCase.description = form.description
        rcaCase.companyName = form.companyName
        rcaCase.companyProducts = form.companyProducts
        rcaCase.isMultinational = form.isMultinational
        val isOwner = user.owns(rcaCase)
        if (isOwner) {
            rcaCase.isCasePublic = form.isCasePublic
            rcaCase.anonymousEditing = form.anonymousEditing
        }
        rcaCase.updated = LocalDateTime.now()

        repository.updateDetails(rcaCase, withVisibility = isOwner)
        return "redirect:/cases/${rcaCase.URLHash}"
    }

    @GetMapping("/new")
    fun newCase(request: HttpServletRequest, model: Model): String {
        request.session?.setAttribute("activePage", "index")
        return createView(requireUser(), RcaCaseForm(), model)
    }

    @PostMapping
    fun createCase(@ModelAttribute("form") form: RcaCaseForm, model: Model): String {
        val creator = requireUser()
        if (!isValid(form, model)) {
            return createView(creator, form, model)
        }
        return "redirect:/cases/${creationService.create(form, creator).URLHash}"
    }

    private fun createView(user: User, form: RcaCaseForm, model: Model): String {
        model.addAttribute("form", form)
        model.addAttribute("importableCases", repository.findAllById(user.caseIds))
        addOptions(model)
        return "RcaCaseController/create"
    }

    private fun editView(rcaCase: RcaCase, user: User, form: RcaCaseForm, model: Model): String {
        model.addAttribute("form", form)
        model.addAttribute("rcaCase", rcaCase)
        model.addAttribute("isOwner", user.owns(rcaCase))
        addOptions(model)
        return "RcaCaseController/edit"
    }

    private fun addOptions(model: Model) {
        model.addAttribute("caseTypes", RcaCaseType.entries)
        model.addAttribute("companySizes", CompanySize.entries)
    }

    /** Adds message keys under "errors" for the invalid fields. */
    private fun isValid(form: RcaCaseForm, model: Model): Boolean {
        val errors = buildMap {
            if (form.caseName.isBlank()) put("caseName", "validation.required")
            if (form.caseName.trim().length > MAX_LENGTH) put("caseName", "validation.tooLong")
            if (form.problemName.trim().length > MAX_LENGTH) put("problemName", "validation.tooLong")
            if (form.companyName.length > MAX_LENGTH) put("companyName", "validation.tooLong")
        }
        if (errors.isNotEmpty()) model.addAttribute("errors", errors)
        return errors.isEmpty()
    }

    private fun findCase(urlHash: String): RcaCase =
        repository.findWithoutCauses(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")

    private fun requireUser(): User =
        userRepository.currentUser()
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")

    private fun requireMember(rcaCase: RcaCase): User =
        userRepository.currentUser()?.takeIf { it.isMemberOf(rcaCase) }
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to edit this RCA case")

    private companion object {
        const val MAX_LENGTH = 255
    }
}
