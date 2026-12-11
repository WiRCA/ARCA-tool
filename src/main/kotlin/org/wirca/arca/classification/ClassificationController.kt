package org.wirca.arca.classification

import org.springframework.dao.DataIntegrityViolationException
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.controller.CaseEventStream
import org.wirca.arca.user.UserRepository

@Controller
class ClassificationController(
    private val classificationRepository: ClassificationRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) {
    @PostMapping("/ClassificationController/createClassification")
    @ResponseBody
    fun createClassification(
        @RequestParam rcaCaseId: Long,
        @RequestParam type: Int,
        @RequestParam name: String,
        @RequestParam abbreviation: String,
        @RequestParam explanation: String,
    ): Map<String, Any> {
        val userId = requireCaseOwner(rcaCaseId)
        if (!isValidType(type)) {
            return error("Invalid classification type")
        }
        if (name.isBlank()) {
            return error("Classification name is required")
        }
        if (listOf(name, abbreviation, explanation).any { it.length > MAX_LENGTH }) {
            return error("The name, abbreviation and explanation can have at most $MAX_LENGTH characters")
        }
        val id = classificationRepository.create(rcaCaseId, userId, type, name, abbreviation, explanation)
            ?: return error("Invalid RCA case")
        eventStream.publish(
            rcaCaseId,
            mapOf(
                "type" to "addclassificationevent",
                "id" to id,
                "name" to name,
                "dimension" to type,
                "abbreviation" to abbreviation,
                "explanation" to explanation,
            ),
        )
        return mapOf("success" to true, "id" to id)
    }

    @PostMapping("/ClassificationController/editClassification")
    @ResponseBody
    fun editClassification(
        @RequestParam rcaCaseId: Long,
        @RequestParam classificationId: Long,
        @RequestParam type: Int,
        @RequestParam name: String,
        @RequestParam abbreviation: String,
        @RequestParam explanation: String,
    ): Map<String, Any> {
        requireCaseOwner(rcaCaseId)
        if (!isValidType(type)) {
            return error("Invalid classification type")
        }
        if (name.isBlank()) {
            return error("Classification name is required")
        }
        if (listOf(name, abbreviation, explanation).any { it.length > MAX_LENGTH }) {
            return error("The name, abbreviation and explanation can have at most $MAX_LENGTH characters")
        }
        if (classificationRepository.update(rcaCaseId, classificationId, type, name, abbreviation, explanation) != 1) {
            return error("Invalid classification ID")
        }
        eventStream.publish(
            rcaCaseId,
            mapOf(
                "type" to "editclassificationevent",
                "id" to classificationId,
                "name" to name,
                "dimension" to type,
                "abbreviation" to abbreviation,
                "explanation" to explanation,
            ),
        )
        return mapOf("success" to true)
    }

    @PostMapping("/ClassificationController/removeClassification")
    @ResponseBody
    fun removeClassification(
        @RequestParam rcaCaseId: Long,
        @RequestParam classificationId: Long,
    ): Map<String, Any> {
        requireCaseOwner(rcaCaseId)
        val classification = classificationRepository.findById(classificationId)
        if (classification?.rcaCase?.id != rcaCaseId) {
            return error("Invalid classification ID")
        }
        return try {
            if (classificationRepository.delete(rcaCaseId, classificationId) != 1) {
                error("Invalid classification ID")
            } else {
                eventStream.publish(
                    rcaCaseId,
                    mapOf(
                        "type" to "removeclassificationevent",
                        "id" to classificationId,
                        "dimension" to classification.classificationDimension,
                    ),
                )
                mapOf("success" to true)
            }
        } catch (_: DataIntegrityViolationException) {
            error("The classification is in use.")
        }
    }

    private fun requireCaseOwner(caseId: Long): Long {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authentication required")
        }
        val user = userRepository.findByEmail(authentication.name).orElse(null)
            ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user not found")
        val userId = user.id ?: throw ResponseStatusException(HttpStatus.FORBIDDEN, "Authenticated user has no id")
        val access = classificationRepository.findCaseAccess(caseId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (access.ownerId != userId) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only the case owner can edit classifications")
        }
        return userId
    }

    private fun isValidType(type: Int): Boolean =
        type == 1 || type == 2

    private fun error(message: String): Map<String, Any> =
        mapOf("error" to message)

    private companion object {
        const val MAX_LENGTH = 255
    }
}
