package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CauseLikeState
import org.wirca.arca.rca.CauseRepository
import org.wirca.arca.user.UserRepository

@Controller
class CauseController(
    private val causeRepository: CauseRepository,
    private val userRepository: UserRepository,
) {
    @PostMapping("/CauseController/addCause")
    @ResponseBody
    fun addCause(
        @RequestParam causeId: Long,
        @RequestParam name: String,
        @RequestParam(required = false, defaultValue = "false") classify: Boolean,
    ) {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authentication required")
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null)
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user not found")
        val userId = user.id
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user has no id")
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!access.isCasePublic && access.caseOwnerId != userId && access.caseId !in user.caseIds) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 255) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Cause name must be between 1 and 255 characters")
        }
        causeRepository.createChild(causeId, trimmedName, userId)
    }

    @PostMapping("/CauseController/deleteCause")
    @ResponseBody
    fun deleteCause(@RequestParam causeId: Long) {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authentication required")
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null)
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user not found")
        val userId = user.id
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user has no id")
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!access.isCasePublic && access.caseOwnerId != userId && access.caseId !in user.caseIds) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        if (access.isRootCause || (access.creatorId != userId && access.caseOwnerId != userId)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to delete this cause")
        }
        if (!causeRepository.deleteCause(causeId, userId)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Cause could not be deleted")
        }
    }

    @PostMapping("/CauseController/like")
    @ResponseBody
    fun like(@RequestParam causeId: Long): CauseLikeState = updateLike(causeId, add = true)

    @PostMapping("/CauseController/dislike")
    @ResponseBody
    fun dislike(@RequestParam causeId: Long): CauseLikeState = updateLike(causeId, add = false)

    @PostMapping("/CauseController/nodeMoved")
    @ResponseBody
    fun nodeMoved(
        @RequestParam causeId: Long,
        @RequestParam x: Int,
        @RequestParam y: Int,
    ) {
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val authentication = SecurityContextHolder.getContext().authentication
        val user = if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            null
        } else {
            userRepository.findByEmail(authentication.name).orElse(null)
        }
        val userId = user?.id
        if (!access.isCasePublic && (userId == null || (access.caseOwnerId != userId && access.caseId !in user.caseIds))) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        if (causeRepository.updateCoordinates(causeId, x, y) != 1) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        }
    }

    private fun updateLike(causeId: Long, add: Boolean): CauseLikeState {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authentication required")
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null)
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user not found")
        val userId = user.id
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user has no id")
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!access.isCasePublic && access.caseOwnerId != userId && access.caseId !in user.caseIds) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        val state = causeRepository.findLikeState(causeId, userId, access.caseOwnerId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (add) {
            if (!state.isOwner && state.hasLiked) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "Cause is already liked")
            }
            causeRepository.addLike(causeId, userId, allowDuplicate = state.isOwner)
        } else {
            if (state.count == 0 || (!state.isOwner && !state.hasLiked)) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "User has not liked this cause")
            }
            causeRepository.removeLike(causeId, userId)
        }
        return causeRepository.findLikeState(causeId, userId, access.caseOwnerId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
    }

    @PostMapping("/causes/{causeId}/rename")
    @ResponseBody
    fun renameCause(@PathVariable causeId: Long, @RequestParam name: String): Boolean {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user not found")
        val userId = user.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user has no id")
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val canAccess = access.isCasePublic || access.caseOwnerId == userId || access.caseId in user.caseIds
        if (!canAccess) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        if (access.isRootCause || (access.creatorId != userId && access.caseOwnerId != userId)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to rename this cause")
        }
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 255) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Cause name must be between 1 and 255 characters")
        }
        if (causeRepository.rename(causeId, trimmedName, userId) != 1) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Cause could not be renamed")
        }
        return true
    }
}
