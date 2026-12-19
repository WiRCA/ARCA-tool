package org.wirca.arca.monitoring

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.context.MessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.cause.StatusOfCorrection
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.rcacase.owns
import org.wirca.arca.user.UserRepository

@Controller
class MonitoringController(
    private val monitoringRepository: MonitoringRepository,
    private val monitoredCases: MonitoredCases,
    private val userRepository: UserRepository,
    private val rcaCaseRepository: RcaCaseRepository,
    private val messageSource: MessageSource,
) {
    @GetMapping("/monitoring")
    fun index(request: HttpServletRequest, model: Model): String {
        request.getSession(false)?.setAttribute("activePage", "monitoring")
        val user = userRepository.currentUser()
        val cases = rcaCaseRepository.findAllById(user?.caseIds.orEmpty()).sortedBy { it.id }
        model.addAttribute("loggedIn", user != null)
        model.addAttribute("cases", cases.map { MonitoredCase(requireNotNull(it.id), it.caseName, mine = user.owns(it)) })
        return "MonitoringController/index"
    }

    @GetMapping("/monitoring/causes-and-corrections/export.csv")
    fun exportCsv(
        @RequestParam(defaultValue = "") whatToShow: List<String>,
        @RequestParam(defaultValue = "") selectedCases: List<Long>,
        @RequestParam(defaultValue = "false") allCases: Boolean,
        @RequestParam(defaultValue = "") selectedCauseStatuses: List<StatusOfCause>,
        @RequestParam(defaultValue = "") selectedCorrectionStatuses: List<StatusOfCorrection>,
    ): ResponseEntity<String> {
        val caseIds = monitoredCases.ids(selectedCases, allCases)
        val showCauses = "causes" in whatToShow
        val showCorrections = "corrections" in whatToShow
        val causes = if (showCauses) {
            monitoringRepository.findCauses(caseIds, selectedCauseStatuses)
        } else {
            emptyList()
        }
        val corrections = if (showCorrections) {
            monitoringRepository.findCorrections(
                caseIds,
                // Together with causes, all corrections of the listed causes are shown regardless of their status.
                if (showCauses) emptyList() else selectedCorrectionStatuses,
            )
        } else {
            emptyList()
        }
        val csv = MonitoringCsvFormatter(messageSource).format(showCauses, showCorrections, causes, corrections)
        return ResponseEntity.ok()
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("arca-monitoring.csv").build().toString(),
            )
            .contentType(MediaType.parseMediaType("text/csv"))
            .body(csv)
    }
}

/** A case that can be chosen on the page. */
data class MonitoredCase(val id: Long, val name: String, val mine: Boolean)
