package org.wirca.arca.classification

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.CauseClassificationsApi
import org.wirca.arca.api.model.CauseClassifications
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.rcacase.canEditGraph
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.user.UserRepository

@RestController
class CauseClassificationController(
    private val causeRepository: CauseRepository,
    private val classificationPairRepository: ClassificationPairRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) : CauseClassificationsApi {
    override fun setCauseClassifications(causeId: Long, causeClassifications: CauseClassifications) {
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        if (!userRepository.currentUser().canEditGraph(access)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You may not change this RCA case")
        }

        val pairs = causeClassifications.classifications.map { pair ->
            if (pair.parentId <= 0L || pair.childId <= 0L) {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid classification pair")
            }
            pair.parentId to pair.childId
        }
        try {
            if (!classificationPairRepository.replaceForCause(causeId, pairs)) {
                throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
            }
        } catch (exception: IllegalArgumentException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, exception.message)
        }
        val classifications = classificationPairRepository.findByCauseId(causeId)
            .map { listOf(it.parent.id, it.child.id) }
        eventStream.publish(
            access.caseId,
            mapOf("type" to "causeclassificationevent", "causeId" to causeId, "classifications" to classifications),
        )
    }
}
