package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CorrectionLikeState
import org.wirca.arca.rca.CorrectionRepository
import org.wirca.arca.user.UserRepository

@Controller
class CorrectionController(
    private val correctionRepository: CorrectionRepository,
    private val userRepository: UserRepository,
) {
    @PostMapping("/corrections/{correctionId}/like")
    @ResponseBody
    fun like(@PathVariable correctionId: Long): CorrectionLikeState =
        updateLike(correctionId, add = true)

    @PostMapping("/corrections/{correctionId}/dislike")
    @ResponseBody
    fun dislike(@PathVariable correctionId: Long): CorrectionLikeState =
        updateLike(correctionId, add = false)

    private fun updateLike(correctionId: Long, add: Boolean): CorrectionLikeState {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authentication required")
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null)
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
}
