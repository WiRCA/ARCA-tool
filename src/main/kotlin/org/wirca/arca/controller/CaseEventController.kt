package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.user.UserRepository
import java.util.concurrent.Callable

@Controller
class CaseEventController(
    private val caseRepository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) {
    @GetMapping("/{urlHash}/update/{lastReceived}")
    @ResponseBody
    fun waitMessages(
        @PathVariable urlHash: String,
        @PathVariable lastReceived: Long,
    ): Callable<List<IndexedCaseEvent>> {
        if (lastReceived < 0) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Last received event id cannot be negative")
        }
        val rcaCase = caseRepository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!canAccessCase(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        val caseId = rcaCase.id
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case has no id")
        return Callable {
            try {
                eventStream.awaitEvents(caseId, lastReceived)
            } catch (_: StaleCaseEventCursorException) {
                throw ResponseStatusException(HttpStatus.GONE, "Event history is no longer available; reload the case page")
            }
        }
    }

    private fun canAccessCase(rcaCase: org.wirca.arca.rca.RcaCase): Boolean {
        if (rcaCase.isCasePublic) {
            return true
        }
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            return false
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null) ?: return false
        return user.id == rcaCase.ownerId || rcaCase.id in user.caseIds
    }
}
