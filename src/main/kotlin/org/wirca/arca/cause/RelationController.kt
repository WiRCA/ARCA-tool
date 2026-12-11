package org.wirca.arca.cause

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.RelationsApi
import org.wirca.arca.api.model.NewRelation
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.rcacase.canEditGraph
import org.wirca.arca.user.UserRepository

@RestController
class RelationController(
    private val causeRepository: CauseRepository,
    private val relationRepository: RelationRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) : RelationsApi {
    override fun addRelation(causeId: Long, newRelation: NewRelation) {
        val sourceId = causeId
        val targetId = newRelation.toId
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

    override fun deleteRelation(causeId: Long, toId: Long) {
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
        if (!user.canEditGraph(fromAccess) || !user.canEditGraph(toAccess)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You may not change this RCA case")
        }
        return fromAccess to toAccess
    }

}
