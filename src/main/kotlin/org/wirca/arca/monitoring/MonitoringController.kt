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
        model.addAttribute("causeStatuses", StatusOfCause.entries)
        model.addAttribute("correctionStatuses", StatusOfCorrection.entries)
        return "MonitoringController/index"
    }

    @GetMapping("/monitoring/case-selecting")
    fun caseSelecting(@RequestParam(defaultValue = "") showCases: String, model: Model): String {
        val selected = showCases.csvValues()
        val currentUser = userRepository.currentUser()
        val cases = rcaCaseRepository.findAll().filter { rcaCase ->
            ("publicCases" in selected && rcaCase.isCasePublic) ||
                ("myCases" in selected && currentUser?.id == rcaCase.ownerId) ||
                ("sharedCases" in selected && currentUser?.caseIds?.contains(rcaCase.id) == true &&
                    currentUser.id != rcaCase.ownerId)
        }
        val casesPerPage = 9
        model.addAttribute("casePages", cases.sortedBy { it.id }.chunked(casesPerPage))
        return "MonitoringController/caseSelecting"
    }

    @GetMapping("/monitoring/causes-and-corrections")
    fun causesAndCorrections(
        @RequestParam(defaultValue = "") whatToShow: String,
        @RequestParam(defaultValue = "") selectedCases: String,
        @RequestParam(defaultValue = "false") allCases: Boolean,
        @RequestParam(defaultValue = "") selectedCauseStatuses: String,
        @RequestParam(defaultValue = "") selectedCorrectionStatuses: String,
        model: Model,
    ): String {
        val caseIds = monitoredCases.ids(selectedCases.csvLongs(), allCases)
        val showCauses = "causes" in whatToShow.csvValues()
        val showCorrections = "corrections" in whatToShow.csvValues()
        val user = userRepository.currentUser()
        model.addAttribute("currentUserId", user?.id)
        model.addAttribute("causeStatuses", StatusOfCause.entries)
        model.addAttribute("correctionStatuses", StatusOfCorrection.entries)
        model.addAttribute("showCauses", showCauses)
        model.addAttribute("showCorrections", showCorrections)
        val causes = if (showCauses) monitoringRepository.findCauses(caseIds, selectedCauseStatuses.csvInts(), user?.id) else emptyList()
        // Together with causes, all corrections of the listed causes are shown regardless of their status.
        val correctionStatuses = if (showCauses) emptyList() else selectedCorrectionStatuses.csvInts()
        val corrections =
            if (showCorrections) monitoringRepository.findCorrections(caseIds, correctionStatuses, user?.id) else emptyList()
        model.addAttribute("causes", causes)
        model.addAttribute("corrections", corrections)
        model.addAttribute("correctionsByCause", corrections.groupBy { it.causeId })
        return "MonitoringController/causesAndCorrections"
    }

    @GetMapping("/monitoring/causes-and-corrections/export.csv")
    fun exportCsv(
        @RequestParam(defaultValue = "") whatToShow: String,
        @RequestParam(defaultValue = "") selectedCases: String,
        @RequestParam(defaultValue = "false") allCases: Boolean,
        @RequestParam(defaultValue = "") selectedCauseStatuses: String,
        @RequestParam(defaultValue = "") selectedCorrectionStatuses: String,
    ): ResponseEntity<String> {
        val caseIds = monitoredCases.ids(selectedCases.csvLongs(), allCases)
        val showCauses = "causes" in whatToShow.csvValues()
        val showCorrections = "corrections" in whatToShow.csvValues()
        val causes = if (showCauses) {
            monitoringRepository.findCauses(caseIds, selectedCauseStatuses.csvInts())
        } else {
            emptyList()
        }
        val corrections = if (showCorrections) {
            monitoringRepository.findCorrections(
                caseIds,
                if (showCauses) emptyList() else selectedCorrectionStatuses.csvInts(),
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

    /** The page sends lists with a trailing comma. */
    private fun String.csvValues(): List<String> =
        split(',').map(String::trim).filter(String::isNotEmpty)

    private fun String.csvLongs(): List<Long> = csvValues().mapNotNull(String::toLongOrNull)

    private fun String.csvInts(): List<Int> = csvValues().mapNotNull(String::toIntOrNull)
}
