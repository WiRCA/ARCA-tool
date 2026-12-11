package org.wirca.arca.classification

import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.rcacase.canEditGraph
import org.wirca.arca.user.UserRepository
import org.wirca.arca.web.resolveParameterAlias

@Controller
class CauseClassificationController(
    private val causeRepository: CauseRepository,
    private val classificationPairRepository: ClassificationPairRepository,
    private val userRepository: UserRepository,
    private val eventStream: CaseEventStream,
) {
    @PostMapping("/CauseController/setClassifications")
    @ResponseBody
    fun setClassifications(
        @RequestParam causeId: Long,
        @RequestParam(name = "classifications", required = false) classifications: String?,
        @RequestParam(name = "rawClassifications", required = false) legacyClassifications: String? = null,
    ): Map<String, Boolean> {
        val rawClassifications =
            resolveParameterAlias("classifications", classifications, "rawClassifications", legacyClassifications)
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val authentication = SecurityContextHolder.getContext().authentication
        val user = if (authentication == null || !authentication.isAuthenticated || authentication.name == "anonymousUser") {
            null
        } else {
            userRepository.findByEmail(authentication.name).orElse(null)
        }
        if (!user.canEditGraph(access)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You may not change this RCA case")
        }

        val pairs = parsePairs(rawClassifications)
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
        return mapOf("success" to true)
    }

    private fun parsePairs(rawClassifications: String): List<Pair<Long, Long>> {
        if (rawClassifications.isEmpty()) {
            return emptyList()
        }
        return rawClassifications.split(';').map { item ->
            val values = item.split(':')
            if (values.size != 2) {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid classification pair")
            }
            val parentId = values[0].toLongOrNull()
            val childId = values[1].toLongOrNull()
            if (parentId == null || childId == null || parentId <= 0L || childId <= 0L) {
                throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid classification pair")
            }
            parentId to childId
        }
    }
}
