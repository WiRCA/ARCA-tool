package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.security.core.context.SecurityContextHolder
import org.wirca.arca.rca.StatusOfCause
import org.wirca.arca.rca.StatusOfCorrection
import org.wirca.arca.rca.ClassificationRelationMapData
import org.wirca.arca.rca.ClassificationTableData
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.user.UserRepository

@Controller
class MonitoringController(
    private val monitoringRepository: MonitoringRepository,
    private val userRepository: UserRepository,
    private val rcaCaseRepository: RcaCaseRepository,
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
        val currentUser = currentUser()
        val cases = rcaCaseRepository.findAll().filter { rcaCase ->
            ("publicCases" in selected && rcaCase.isCasePublic) ||
                ("myCases" in selected && currentUser?.id == rcaCase.ownerId) ||
                ("sharedCases" in selected && currentUser?.caseIds?.contains(rcaCase.id) == true &&
                    currentUser.id != rcaCase.ownerId)
        }
        model.addAttribute("cases", cases.sortedBy { it.id })
        return "MonitoringController/caseSelecting"
    }

    @GetMapping("/monitoring/dimension-diagram")
    @ResponseBody
    fun dimensionDiagram(@RequestParam(defaultValue = "") selectedCases: String): String =
        selectedRcaCases(selectedCases).let { ClassificationRelationMapData.fromCases(it).toJson() }

    @GetMapping("/monitoring/classification-table")
    @ResponseBody
    fun classificationTable(@RequestParam(defaultValue = "") selectedCases: String): String =
        selectedRcaCases(selectedCases).let { ClassificationTableData.fromCases(it).toJson() }

    @GetMapping("/monitoring/causes-and-corrections")
    fun causesAndCorrections(
        @RequestParam(defaultValue = "") whatToShow: List<String>,
        @RequestParam(defaultValue = "") selectedCases: List<Long>,
        @RequestParam(defaultValue = "false") allCases: Boolean,
        @RequestParam(defaultValue = "") selectedCauseStatuses: List<Int>,
        @RequestParam(defaultValue = "") selectedCorrectionStatuses: List<Int>,
        model: Model,
    ): String {
        val caseIds = resolveCaseIds(selectedCases, allCases)
        val showCauses = "causes" in whatToShow
        val showCorrections = "corrections" in whatToShow
        model.addAttribute("showCauses", showCauses)
        model.addAttribute("showCorrections", showCorrections)
        model.addAttribute("causes", if (showCauses) monitoringRepository.findCauses(caseIds, selectedCauseStatuses) else emptyList<MonitoringCauseRow>())
        model.addAttribute("corrections", if (showCorrections) monitoringRepository.findCorrections(caseIds, selectedCorrectionStatuses) else emptyList<MonitoringCorrectionRow>())
        return "MonitoringController/causesAndCorrections"
    }

    @PostMapping("/monitoring/causes/{causeId}/status")
    fun changeCauseStatus(@PathVariable causeId: Long, @RequestParam status: Int): Boolean {
        val user = currentUser() ?: return false
        val ownerId = user.id ?: return false
        val newStatus = StatusOfCause.entries.firstOrNull { it.value == status } ?: return false
        return monitoringRepository.updateCauseStatus(causeId, newStatus, ownerId) > 0
    }

    @PostMapping("/monitoring/corrections/{correctionId}/status")
    fun changeCorrectionStatus(@PathVariable correctionId: Long, @RequestParam status: Int): Boolean {
        val user = currentUser() ?: return false
        val ownerId = user.id ?: return false
        val newStatus = StatusOfCorrection.entries.firstOrNull { it.value == status } ?: return false
        return monitoringRepository.updateCorrectionStatus(correctionId, newStatus, ownerId) > 0
    }

    private fun resolveCaseIds(selectedCases: List<Long>, allCases: Boolean): Set<Long> {
        if (!allCases) return selectedCases.toSet()
        return ((currentUser()?.caseIds ?: emptySet()) + monitoringRepository.findPublicCaseIds()).toSet()
    }

    private fun currentUser() =
        SecurityContextHolder.getContext().authentication?.name
            ?.let { userRepository.findByEmail(it).orElse(null) }

    private fun selectedRcaCases(value: String) =
        value.csvValues().mapNotNull { it.toLongOrNull() }.mapNotNull(rcaCaseRepository::findById)

    private fun String.csvValues(): List<String> =
        split(',').map(String::trim).filter(String::isNotEmpty)
}
