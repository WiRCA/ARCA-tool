package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CauseRepository
import org.wirca.arca.rca.CorrectionLikeState
import org.wirca.arca.rca.CorrectionRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

@Controller
class CorrectionController(
    private val correctionRepository: CorrectionRepository,
    private val userRepository: UserRepository,
    private val causeRepository: CauseRepository,
    private val eventStream: CaseEventStream,
) {
    @GetMapping("/CauseController/getCorrections")
    fun getCorrections(@RequestParam causeId: Long, model: Model): String {
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val user = authenticatedUser()
        val userId = user?.id
        if (!access.isCasePublic && (userId == null || (access.caseOwnerId != userId && access.caseId !in user.caseIds))) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        model.addAttribute("corrections", correctionRepository.findByCauseId(causeId, userId))
        model.addAttribute("canLikeCorrections", userId != null)
        return "CorrectionController/getCorrections"
    }

    @PostMapping("/CauseController/addCorrection")
    @ResponseBody
    fun addCorrection(
        @RequestParam(name = "toId", required = false) toId: Long?,
        @RequestParam name: String,
        @RequestParam description: String,
        @RequestParam(name = "causeId", required = false) legacyCauseId: Long? = null,
    ) {
        val causeId = resolveParameterAlias("toId", toId, "causeId", legacyCauseId)
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val user = authenticatedUser()
        val userId = user?.id
        if (!access.isCasePublic && (userId == null || (access.caseOwnerId != userId && access.caseId !in user.caseIds))) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        if (name.isBlank() || name.length > 255 || description.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Correction name and description are required")
        }
        if (correctionRepository.createForCause(causeId, name, description) == null) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        }
        eventStream.publish(
            access.caseId,
            mapOf("type" to "addcorrectionevent", "correctionTo" to causeId.toString(), "name" to name, "description" to description),
        )
    }

    @PostMapping("/corrections/{correctionId}/like")
    @ResponseBody
    fun like(@PathVariable correctionId: Long): CorrectionLikeState =
        updateLike(correctionId, add = true)

    @PostMapping("/corrections/{correctionId}/dislike")
    @ResponseBody
    fun dislike(@PathVariable correctionId: Long): CorrectionLikeState =
        updateLike(correctionId, add = false)

    @PostMapping("/CorrectionController/like")
    @ResponseBody
    fun legacyLike(@RequestParam("correctionId") correctionId: Long): CorrectionLikeState =
        updateLike(correctionId, add = true)

    @PostMapping("/CorrectionController/dislike")
    @ResponseBody
    fun legacyDislike(@RequestParam("correctionId") correctionId: Long): CorrectionLikeState =
        updateLike(correctionId, add = false)

    private fun updateLike(correctionId: Long, add: Boolean): CorrectionLikeState {
        val user = authenticatedUser()
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user not found")
        val userId = user.id ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user has no id")
        val access = correctionRepository.findAccess(correctionId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Correction not found")
        if (!access.isCasePublic && access.caseOwnerId != userId && access.caseId !in user.caseIds) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }

        if (add) {
            correctionRepository.addLike(correctionId, userId, allowDuplicate = access.caseOwnerId == userId)
        } else {
            correctionRepository.removeLike(correctionId, userId)
        }
        return correctionRepository.findLikeState(correctionId, userId, access.caseOwnerId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Correction not found")
    }

    private fun authenticatedUser(): User? {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            return null
        }
        return userRepository.findByEmail(authentication.name).orElse(null)
    }
}
