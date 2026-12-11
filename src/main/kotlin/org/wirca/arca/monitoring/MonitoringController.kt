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
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.cause.StatusOfCorrection
import org.wirca.arca.classification.ClassificationRelationMapData
import org.wirca.arca.classification.ClassificationTableData
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.canView
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.user.UserRepository

@Controller
class MonitoringController(
    private val monitoringRepository: MonitoringRepository,
    private val userRepository: UserRepository,
    private val rcaCaseRepository: RcaCaseRepository,
    private val messageSource: MessageSource,
) {
    @GetMapping("/monitoring", "/MonitoringController/index")
    fun index(request: HttpServletRequest, model: Model): String {
        request.getSession(false)?.setAttribute("activePage", "monitoring")
        model.addAttribute("causeStatuses", StatusOfCause.entries)
        model.addAttribute("correctionStatuses", StatusOfCorrection.entries)
        return "MonitoringController/index"
    }

    @GetMapping("/monitoring/case-selecting", "/MonitoringController/rcaCaseSelecting")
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

    @GetMapping("/monitoring/dimension-diagram", "/MonitoringController/dimensionDiagram")
    @ResponseBody
    fun dimensionDiagram(@RequestParam(defaultValue = "") selectedCases: String): ClassificationRelationMapData =
        ClassificationRelationMapData.fromCases(selectedRcaCases(selectedCases))

    @GetMapping("/monitoring/classification-table", "/MonitoringController/classificationTable")
    @ResponseBody
    fun classificationTable(@RequestParam(defaultValue = "") selectedCases: String): ClassificationTableData =
        ClassificationTableData.fromCases(selectedRcaCases(selectedCases), message("classificationTablePage.total"))

    @GetMapping("/monitoring/causes-and-corrections", "/MonitoringController/causesAndCorrections")
    fun causesAndCorrections(
        @RequestParam(defaultValue = "") whatToShow: String,
        @RequestParam(defaultValue = "") selectedCases: String,
        @RequestParam(defaultValue = "false") allCases: Boolean,
        @RequestParam(defaultValue = "") selectedCauseStatuses: String,
        @RequestParam(defaultValue = "") selectedCorrectionStatuses: String,
        model: Model,
    ): String {
        val caseIds = resolveCaseIds(selectedCases.csvLongs(), allCases)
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

    @GetMapping(
        "/monitoring/causes-and-corrections",
        "/MonitoringController/causesAndCorrections",
        params = ["csvExport=true"],
    )
    fun exportCsv(
        @RequestParam(defaultValue = "") whatToShow: String,
        @RequestParam(defaultValue = "") selectedCases: String,
        @RequestParam(defaultValue = "false") allCases: Boolean,
        @RequestParam(defaultValue = "") selectedCauseStatuses: String,
        @RequestParam(defaultValue = "") selectedCorrectionStatuses: String,
    ): ResponseEntity<String> {
        val caseIds = resolveCaseIds(selectedCases.csvLongs(), allCases)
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

    @PostMapping("/monitoring/causes/{causeId}/status")
    @ResponseBody
    fun changeCauseStatus(@PathVariable causeId: Long, @RequestParam status: Int): Boolean =
        updateCauseStatus(causeId, status)

    @PostMapping("/MonitoringController/changeCauseStatus")
    @ResponseBody
    fun legacyChangeCauseStatus(
        @RequestParam("causeId") causeId: Long,
        @RequestParam("statusOfCause") statusOfCause: String,
    ): Boolean =
        updateCauseStatus(
            causeId,
            StatusOfCause.entries.firstOrNull { it.name == statusOfCause || it.value.toString() == statusOfCause }?.value
                ?: return false,
        )

    private fun updateCauseStatus(causeId: Long, status: Int): Boolean {
        val user = userRepository.currentUser() ?: return false
        val ownerId = user.id ?: return false
        val newStatus = StatusOfCause.entries.firstOrNull { it.value == status } ?: return false
        return monitoringRepository.updateCauseStatus(causeId, newStatus, ownerId) > 0
    }

    @PostMapping("/monitoring/corrections/{correctionId}/status")
    @ResponseBody
    fun changeCorrectionStatus(@PathVariable correctionId: Long, @RequestParam status: Int): Boolean =
        updateCorrectionStatus(correctionId, status)

    @PostMapping("/MonitoringController/changeCorrectionStatus")
    @ResponseBody
    fun legacyChangeCorrectionStatus(
        @RequestParam("correctionId") correctionId: Long,
        @RequestParam("statusOfCorrection") statusOfCorrection: String,
    ): Boolean =
        updateCorrectionStatus(
            correctionId,
            StatusOfCorrection.entries.firstOrNull {
                it.name == statusOfCorrection || it.value.toString() == statusOfCorrection
            }?.value ?: return false,
        )

    private fun updateCorrectionStatus(correctionId: Long, status: Int): Boolean {
        val user = userRepository.currentUser() ?: return false
        val ownerId = user.id ?: return false
        val newStatus = StatusOfCorrection.entries.firstOrNull { it.value == status } ?: return false
        return monitoringRepository.updateCorrectionStatus(correctionId, newStatus, ownerId) > 0
    }

    /** Only cases that the current user may view, whatever was requested. */
    private fun resolveCaseIds(selectedCases: List<Long>, allCases: Boolean): Set<Long> {
        val user = userRepository.currentUser()
        if (allCases) return user?.caseIds.orEmpty() + monitoringRepository.findPublicCaseIds()
        return rcaCaseRepository.findAllById(selectedCases.distinct())
            .filter { user.canView(it) }
            .mapNotNull { it.id }
            .toSet()
    }

    private fun message(key: String): String =
        messageSource.getMessage(key, null, LocaleContextHolder.getLocale())

    private fun selectedRcaCases(value: String): List<RcaCase> =
        resolveCaseIds(value.csvLongs(), allCases = false)
            .mapNotNull(rcaCaseRepository::findById)

    /** The page sends lists with a trailing comma. */
    private fun String.csvValues(): List<String> =
        split(',').map(String::trim).filter(String::isNotEmpty)

    private fun String.csvLongs(): List<Long> = csvValues().mapNotNull(String::toLongOrNull)

    private fun String.csvInts(): List<Int> = csvValues().mapNotNull(String::toIntOrNull)
}
