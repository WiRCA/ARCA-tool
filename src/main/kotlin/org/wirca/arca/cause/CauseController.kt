package org.wirca.arca.cause

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.CausesApi
import org.wirca.arca.api.model.CauseRename
import org.wirca.arca.api.model.CreatedId
import org.wirca.arca.api.model.LikeState
import org.wirca.arca.api.model.NewCause
import org.wirca.arca.api.model.Position
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.rcacase.canEditGraph
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.user.UserRepository

@RestController
class CauseController(
    private val causeRepository: CauseRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) : CausesApi {
    override fun addCause(causeId: Long, newCause: NewCause): CreatedId {
        val name = newCause.name
        val classify = newCause.classify ?: false
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val user = userRepository.currentUser()
        if (!user.canEditGraph(access)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You may not change this RCA case")
        }
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || trimmedName.length > 255) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Cause name must be between 1 and 255 characters")
        }
        val childId = causeRepository.createChild(causeId, trimmedName, user?.id)
        val parent = causeRepository.findEventNode(causeId)
            ?: error("Parent cause $causeId could not be loaded for its event")
        val child = causeRepository.findEventNode(childId)
            ?: error("Created cause $childId could not be loaded for its event")
        eventStream.publish(
            access.caseId,
            mapOf(
                "type" to "addcauseevent",
                "text" to child.name,
                "causeFrom" to causeId.toString(),
                "causeTo" to child.id.toString(),
                "creatorId" to child.creatorId?.toString(),
                "x" to (child.x - if (parent.isRootCause) 0 else parent.x).toString(),
                "y" to (child.y - if (parent.isRootCause) 0 else parent.y).toString(),
                "absoluteX" to child.x.toString(),
                "absoluteY" to child.y.toString(),
                "classify" to classify,
            ),
        )
        return CreatedId(childId)
    }

    override fun deleteCause(causeId: Long) {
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
        val cause = causeRepository.findEventNode(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!causeRepository.deleteCause(causeId, userId)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Cause could not be deleted")
        }
        eventStream.publish(
            access.caseId,
            mapOf("type" to "deletecauseevent", "text" to cause.name, "causeId" to causeId.toString()),
        )
    }

    override fun likeCause(causeId: Long): LikeState = updateLike(causeId, add = true).toApi()

    override fun unlikeCause(causeId: Long): LikeState = updateLike(causeId, add = false).toApi()

    override fun moveCause(causeId: Long, position: Position) {
        val (x, y) = position
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!userRepository.currentUser().canEditGraph(access)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You may not change this RCA case")
        }
        if (causeRepository.updateCoordinates(causeId, x, y) != 1) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        }
        eventStream.publish(
            access.caseId,
            mapOf("type" to "nodemovedevent", "causeId" to causeId.toString(), "x" to x.toString(), "y" to y.toString()),
        )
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
        var changed = false
        if (add) {
            if (!state.isOwner && state.hasLiked) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "Cause is already liked")
            }
            changed = causeRepository.addLike(causeId, userId, allowDuplicate = state.isOwner) == 1
        } else {
            if (state.count == 0 || (!state.isOwner && !state.hasLiked)) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "User has not liked this cause")
            }
            changed = causeRepository.removeLike(causeId, userId) == 1
        }
        val updatedState = causeRepository.findLikeState(causeId, userId, access.caseOwnerId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (changed) {
            eventStream.publish(
                access.caseId,
                mapOf("type" to "amountOfLikesEvent", "causeId" to causeId.toString(), "amountOfLikes" to updatedState.count.toString()),
            )
        }
        return updatedState
    }

    override fun renameCause(causeId: Long, causeRename: CauseRename) {
        val name = causeRename.name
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
        eventStream.publish(
            access.caseId,
            mapOf("type" to "causeRenameEvent", "causeId" to causeId.toString(), "newName" to trimmedName),
        )
    }
}

internal fun CauseLikeState.toApi() = LikeState(count = count, hasLiked = hasLiked, isOwner = isOwner)
