package org.wirca.arca.cause

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.CorrectionsApi
import org.wirca.arca.api.model.CorrectiveAction
import org.wirca.arca.api.model.CreatedId
import org.wirca.arca.api.model.LikeState
import org.wirca.arca.api.model.NewCorrection
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.rcacase.canEditGraph
import org.wirca.arca.rcacase.canView
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

@RestController
class CorrectionController(
    private val correctionRepository: CorrectionRepository,
    private val userRepository: UserRepository,
    private val causeRepository: CauseRepository,
    private val eventStream: CaseEventStream,
) : CorrectionsApi {
    override fun listCorrections(causeId: Long): List<CorrectiveAction> {
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val user = authenticatedUser()
        if (!user.canView(access)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        return correctionRepository.findByCauseId(causeId, user?.id)
            .map { CorrectiveAction(it.id, it.name, it.description, it.likeCount, it.hasLiked) }
    }

    override fun addCorrection(causeId: Long, newCorrection: NewCorrection): CreatedId {
        val (name, description) = newCorrection
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!authenticatedUser().canEditGraph(access)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You may not change this RCA case")
        }
        if (name.isBlank() || name.length > 255 || description.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Correction name and description are required")
        }
        val correctionId = correctionRepository.createForCause(causeId, name, description)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        eventStream.publish(
            access.caseId,
            mapOf("type" to "addcorrectionevent", "correctionTo" to causeId.toString(), "name" to name, "description" to description),
        )
        return CreatedId(correctionId)
    }

    override fun likeCorrection(correctionId: Long): LikeState =
        updateLike(correctionId, add = true).let { LikeState(it.count, it.hasLiked, it.isOwner) }

    override fun unlikeCorrection(correctionId: Long): LikeState =
        updateLike(correctionId, add = false).let { LikeState(it.count, it.hasLiked, it.isOwner) }

    private fun updateLike(correctionId: Long, add: Boolean): CorrectionLikeState {
        val user = authenticatedUser()
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")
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
