package org.wirca.arca.classification

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.ClassificationsApi
import org.wirca.arca.api.model.ClassificationInput
import org.wirca.arca.api.model.CreatedId
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.rcacase.owns
import org.wirca.arca.user.UserRepository

@RestController
class ClassificationController(
    private val classificationRepository: ClassificationRepository,
    private val rcaCaseRepository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) : ClassificationsApi {
    override fun createClassification(urlHash: String, classificationInput: ClassificationInput): CreatedId {
        val (caseId, userId) = requireCaseOwner(urlHash)
        val input = validate(classificationInput)
        val id = classificationRepository.create(
            caseId, userId, input.dimension.dimensionId, input.name, input.abbreviation, input.explanation,
        ) ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        eventStream.publish(caseId, input.event("addclassificationevent", id))
        return CreatedId(id)
    }

    override fun updateClassification(urlHash: String, classificationId: Long, classificationInput: ClassificationInput) {
        val (caseId, _) = requireCaseOwner(urlHash)
        val input = validate(classificationInput)
        val updated = classificationRepository.update(
            caseId, classificationId, input.dimension.dimensionId, input.name, input.abbreviation, input.explanation,
        )
        if (updated != 1) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Classification not found")
        }
        eventStream.publish(caseId, input.event("editclassificationevent", classificationId))
    }

    override fun deleteClassification(urlHash: String, classificationId: Long) {
        val (caseId, _) = requireCaseOwner(urlHash)
        val classification = classificationRepository.findById(classificationId)
        if (classification?.rcaCase?.id != caseId) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Classification not found")
        }
        val deleted = try {
            classificationRepository.delete(caseId, classificationId)
        } catch (_: DataIntegrityViolationException) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "The classification is in use.")
        }
        if (deleted != 1) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Classification not found")
        }
        eventStream.publish(
            caseId,
            mapOf("type" to "removeclassificationevent", "id" to classificationId, "dimension" to classification.dimension),
        )
    }

    /** Returns the id of the case and of its owner, who alone may change its classifications. */
    private fun requireCaseOwner(urlHash: String): Pair<Long, Long> {
        val user = userRepository.currentUser()
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")
        val rcaCase = rcaCaseRepository.findWithoutCauses(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!user.owns(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only the case owner can edit classifications")
        }
        val caseId = rcaCase.id ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        val userId = user.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user has no id")
        return caseId to userId
    }

    private fun validate(input: ClassificationInput): ClassificationInput {
        if (input.name.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Classification name is required")
        }
        return input
    }

    private fun ClassificationInput.event(type: String, id: Long): Map<String, Any> =
        mapOf(
            "type" to type,
            "id" to id,
            "name" to name,
            "dimension" to dimension,
            "abbreviation" to abbreviation,
            "explanation" to explanation,
        )
}
