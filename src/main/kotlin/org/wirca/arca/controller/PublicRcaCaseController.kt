package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.context.MessageSource
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.server.ResponseStatusException
import jakarta.servlet.http.HttpServletRequest
import org.wirca.arca.config.PrivateCaseLoginSuccessHandler
import org.wirca.arca.rca.RcaCase
import org.wirca.arca.rca.RcaCaseGraphBootstrapService
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

@Controller
class PublicRcaCaseController(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val messageSource: MessageSource,
    private val graphBootstrapService: RcaCaseGraphBootstrapService,
    private val eventStream: CaseEventStream,
) {

    @GetMapping("/{urlHash}")
    fun show(
        @PathVariable urlHash: String,
        model: Model,
        request: HttpServletRequest,
    ): String {
        val cursorCaseId = repository.findIdByURLHash(urlHash)
        val eventCursorBeforeGraphLoad = cursorCaseId?.let(eventStream::latestEventId)
        val rcaCase = repository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")

        val caseUser = currentUser()
        if (!canAccessCase(rcaCase, caseUser)) {
            val authentication = SecurityContextHolder.getContext().authentication
            if (authentication != null && authentication.isAuthenticated && authentication.name != "anonymousUser") {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
            }
            request.getSession(true).setAttribute(PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH, urlHash)
            return "redirect:/"
        }

        model.addAttribute("rcaCase", rcaCase)
        model.addAttribute("canManageCase", canManageCase(rcaCase, caseUser))
        val caseId = requireNotNull(rcaCase.id) { "Accessible RCA case must have an ID" }
        val authentication = SecurityContextHolder.getContext().authentication
        val authenticatedUserId = caseUser?.id.takeIf {
            authentication != null && authentication.isAuthenticated && authentication.name != "anonymousUser"
        }
        model.addAttribute("canInteractWithGraph", authenticatedUserId != null)
        val csrfToken = (request.getAttribute("_csrf") ?: request.getAttribute(CsrfToken::class.java.name)) as? CsrfToken
        model.addAttribute("csrfToken", csrfToken?.token)
        model.addAttribute("csrfHeaderName", csrfToken?.headerName ?: "X-CSRF-TOKEN")
        val initialEventCursor = if (cursorCaseId == caseId) {
            requireNotNull(eventCursorBeforeGraphLoad)
        } else {
            eventStream.latestEventId(caseId)
        }
        model.addAttribute(
            "graphBootstrap",
            graphBootstrapService.build(
                rcaCase = rcaCase,
                currentUserId = authenticatedUserId,
                initialEventCursor = initialEventCursor,
                caseClassifications = repository.getClassificationsByCaseId(caseId),
            ),
        )
        return "PublicRcaCaseController/show"
    }

    @GetMapping("/{urlHash}/csv")
    fun exportCsv(@PathVariable urlHash: String): ResponseEntity<String> {
        val rcaCase = repository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!canAccessCase(rcaCase, currentUser())) {
            val authentication = SecurityContextHolder.getContext().authentication
            if (authentication != null && authentication.isAuthenticated && authentication.name != "anonymousUser") {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
            }
            return ResponseEntity.status(HttpStatus.FOUND)
                .header(HttpHeaders.LOCATION, "/")
                .build()
        }

        return ResponseEntity.ok()
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("${rcaCase.URLHash}.csv").build().toString(),
            )
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .body(RcaCaseCsvFormatter(messageSource).format(rcaCase))
    }

    private fun canAccessCase(rcaCase: RcaCase, authenticatedUser: User?): Boolean {
        if (rcaCase.isCasePublic) {
            return true
        }

        authenticatedUser ?: return false
        return authenticatedUser.caseIds.contains(rcaCase.id) || authenticatedUser.id == rcaCase.ownerId
    }

    private fun canManageCase(rcaCase: RcaCase, authenticatedUser: User?): Boolean {
        authenticatedUser ?: return false
        return authenticatedUser.id == rcaCase.ownerId || authenticatedUser.caseIds.contains(rcaCase.id)
    }

    private fun currentUser() = SecurityContextHolder.getContext().authentication?.name
        ?.let { userRepository.findByEmail(it).orElse(null) }
}
