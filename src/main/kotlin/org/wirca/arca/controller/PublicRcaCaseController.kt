package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.context.MessageSource
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.RcaCase
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.user.UserRepository

@Controller
class PublicRcaCaseController(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val messageSource: MessageSource,
) {

    @GetMapping("/{urlHash}")
    fun show(@PathVariable urlHash: String, model: Model): String {
        val rcaCase = repository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")

        if (!canAccessCase(rcaCase)) {
            val authentication = SecurityContextHolder.getContext().authentication
            if (authentication != null && authentication.isAuthenticated && authentication.name != "anonymousUser") {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
            }
            return "redirect:/"
        }

        model.addAttribute("rcaCase", rcaCase)
        model.addAttribute("canManageCase", canManageCase(rcaCase))
        return "PublicRcaCaseController/show"
    }

    @GetMapping("/{urlHash}/csv")
    fun exportCsv(@PathVariable urlHash: String): ResponseEntity<String> {
        val rcaCase = repository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!canAccessCase(rcaCase)) {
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

    private fun currentUser() = SecurityContextHolder.getContext().authentication?.name
        ?.let { userRepository.findByEmail(it).orElse(null) }
}
