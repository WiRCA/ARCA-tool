package org.wirca.arca.controller

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rca.CauseAccess
import org.wirca.arca.rca.CauseRepository
import org.wirca.arca.rca.RelationRepository
import org.wirca.arca.user.UserRepository

@Controller
class RelationController(
    private val causeRepository: CauseRepository,
    private val relationRepository: RelationRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) {
    @PostMapping("/CauseController/addRelation")
    @ResponseBody
    fun addRelation(
        @RequestParam(name = "fromId", required = false) fromId: Long?,
        @RequestParam(name = "toID", required = false) toId: Long?,
        @RequestParam(name = "causeId", required = false) legacyFromId: Long? = null,
        @RequestParam(name = "toId", required = false) legacyToId: Long? = null,
    ) {
        val sourceId = resolveParameterAlias("fromId", fromId, "causeId", legacyFromId)
        val targetId = resolveParameterAlias("toID", toId, "toId", legacyToId)
        if (sourceId == targetId) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "A cause cannot be related to itself")
        }
        val (fromAccess, toAccess) = requireSameCaseAccess(sourceId, targetId)
        if (fromAccess.caseId != toAccess.caseId) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Causes must belong to the same RCA case")
        }
        if (relationRepository.createByCauseIds(sourceId, targetId) != 1) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Relation could not be created")
        }
        eventStream.publish(
            fromAccess.caseId,
            mapOf("type" to "addrelationevent", "causeFrom" to sourceId.toString(), "causeTo" to targetId.toString()),
        )
    }

    @PostMapping("/CauseController/deleteRelation")
    @ResponseBody
    fun deleteRelation(
        @RequestParam causeId: Long,
        @RequestParam toId: Long,
    ) {
        val (fromAccess, toAccess) = requireSameCaseAccess(causeId, toId)
        if (fromAccess.caseId != toAccess.caseId) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Causes must belong to the same RCA case")
        }
        if (relationRepository.deleteByCauseIds(causeId, toId) != 1) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Relation not found")
        }
        eventStream.publish(
            fromAccess.caseId,
            mapOf("type" to "deleterelationevent", "causeId" to causeId, "toId" to toId),
        )
    }

    private fun requireSameCaseAccess(fromId: Long, toId: Long): Pair<CauseAccess, CauseAccess> {
        val fromAccess = causeRepository.findAccess(fromId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val toAccess = causeRepository.findAccess(toId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val authentication = SecurityContextHolder.getContext().authentication
        val user = if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            null
        } else {
            userRepository.findByEmail(authentication.name).orElse(null)
        }
        val userId = user?.id
        if (!hasCaseAccess(fromAccess, userId, user?.caseIds.orEmpty()) ||
            !hasCaseAccess(toAccess, userId, user?.caseIds.orEmpty())
        ) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        return fromAccess to toAccess
    }

    private fun hasCaseAccess(access: CauseAccess, userId: Long?, caseIds: Set<Long>): Boolean =
        access.isCasePublic ||
            (userId != null && (access.caseOwnerId == userId || access.caseId in caseIds))
}
