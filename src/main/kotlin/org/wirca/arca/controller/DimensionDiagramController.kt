package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.ClassificationRelationMapData
import org.wirca.arca.rca.RcaCase
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.user.UserRepository

@Controller
class DimensionDiagramController(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
) {
    @GetMapping("/{urlHash}/dimensions")
    fun show(@PathVariable urlHash: String, model: Model): String {
        val rcaCase = repository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        requireAccess(rcaCase)
        val relationMap = ClassificationRelationMapData.fromCase(rcaCase)
        model.addAttribute("rcaCase", rcaCase)
        model.addAttribute("relationMapJson", relationMap.toJson())
        return "DimensionDiagramController/show"
    }

    private fun requireAccess(rcaCase: RcaCase) {
        if (rcaCase.isCasePublic) return
        val email = SecurityContextHolder.getContext().authentication?.name
        val user = email?.let { userRepository.findByEmail(it).orElse(null) }
        if (user == null || (user.id != rcaCase.ownerId && !user.caseIds.contains(rcaCase.id))) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
    }
}
