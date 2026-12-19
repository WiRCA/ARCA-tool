package org.wirca.arca.casepage

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.rcacase.isMemberOf
import org.wirca.arca.user.UserRepository
import java.util.concurrent.Callable

/**
 * `getCaseEvents` of the Events API in `openapi.yaml`. Written by hand, because it answers asynchronously with a
 * [Callable], which the generated interface cannot express; `ApiContractTest` checks that the path matches the spec.
 */
@RestController
class CaseEventController(
    private val caseRepository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) {
    @GetMapping("/api/cases/{urlHash}/events", produces = ["application/json"])
    fun waitMessages(
        @PathVariable urlHash: String,
        @RequestParam("after") lastReceived: Long,
    ): Callable<List<IndexedCaseEvent>> {
        if (lastReceived < 0) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Last received event id cannot be negative")
        }
        // Every open case page calls this at least every 25 seconds, so do not load the graph.
        val rcaCase = caseRepository.findWithoutCauses(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!rcaCase.isCasePublic) {
            // 401 tells an open page that its session has ended, for example because the application was restarted.
            val user = userRepository.currentUser()
                ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")
            if (!user.isMemberOf(rcaCase)) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
            }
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
}
