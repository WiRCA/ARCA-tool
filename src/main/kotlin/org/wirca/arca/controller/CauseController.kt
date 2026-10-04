package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CauseRepository
import org.wirca.arca.user.UserRepository

@Controller
class CauseController(
    private val causeRepository: CauseRepository,
    private val userRepository: UserRepository,
) {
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
