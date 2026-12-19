package org.wirca.arca.casepage

import org.springframework.http.HttpStatus
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.context.MessageSource
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import jakarta.servlet.http.HttpServletRequest
import org.wirca.arca.rcacase.RcaCaseGraphBootstrapService
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.canEditGraph
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.rcacase.isMemberOf
import org.wirca.arca.rcacase.owns
import org.wirca.arca.user.UserRepository
import java.nio.charset.StandardCharsets

@Controller
class PublicRcaCaseController(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val messageSource: MessageSource,
    private val graphBootstrapService: RcaCaseGraphBootstrapService,
    private val eventStream: CaseEventStream,
    private val casePages: CasePageAccess,
) {

    @GetMapping("/cases/{urlHash}")
    fun show(
        @PathVariable urlHash: String,
        model: Model,
        request: HttpServletRequest,
        @RequestParam(required = false) view: String? = null,
    ): String {
        // Read the cursor before the graph, so that events published in between are delivered to the page.
        val eventCursorBeforeGraphLoad = repository.findIdByURLHash(urlHash)?.let(eventStream::latestEventId)
        val rcaCase = casePages.findCase(urlHash, request) ?: return CasePageAccess.LOGIN_REDIRECT

        model.addAttribute("rcaCase", rcaCase)
        val user = userRepository.currentUser()
        val caseId = requireNotNull(rcaCase.id) { "Accessible RCA case must have an ID" }
        model.addAttribute("canManageCase", user.isMemberOf(rcaCase))
        model.addAttribute("isOwner", user.owns(rcaCase))
        model.addAttribute("canEditGraph", user.canEditGraph(rcaCase))
        model.addAttribute(
            "graph",
            graphBootstrapService.build(
                rcaCase = rcaCase,
                currentUserId = user?.id,
                initialEventCursor = eventCursorBeforeGraphLoad ?: eventStream.latestEventId(caseId),
                caseClassifications = repository.getClassificationsByCaseId(caseId),
            ),
        )
        // The page in React, until it replaces the old one
        return if (view == "new") "PublicRcaCaseController/graph" else "PublicRcaCaseController/show"
    }

    @GetMapping("/cases/{urlHash}/export.csv")
    fun exportCsv(@PathVariable urlHash: String, request: HttpServletRequest): ResponseEntity<String> {
        val rcaCase = casePages.findCase(urlHash, request)
            ?: return ResponseEntity.status(HttpStatus.FOUND).header(HttpHeaders.LOCATION, "/").build()

        return ResponseEntity.ok()
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment()
                    .filename("${rcaCase.caseName.replace(" ", "-")}.csv", StandardCharsets.UTF_8)
                    .build().toString(),
            )
            .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
            .body(RcaCaseCsvFormatter(messageSource).format(rcaCase))
    }
}
