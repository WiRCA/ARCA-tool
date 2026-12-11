package org.wirca.arca.classification

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.model.ClassificationInput
import org.wirca.arca.api.model.CreatedId
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class ClassificationControllerTest {
    private val classifications = mock(ClassificationRepository::class.java)
    private val cases = mock(RcaCaseRepository::class.java)
    private val users = mock(UserRepository::class.java)

    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `case owner can create classification`() {
        val owner = setOwnerSession()
        `when`(classifications.create(3L, 10L, 2, "Process", "P", "Explanation")).thenReturn(25L)
        val events = CaseEventStream(0L)

        val response = ClassificationController(classifications, cases, users, events)
            .createClassification("hash", input(ClassificationDimensionId.PROCESS_AREA, "Process"))

        assertEquals(CreatedId(25L), response)
        verify(classifications).create(3L, owner.id!!, 2, "Process", "P", "Explanation")
        val event = events.awaitEvents(3L, 0L, 0L).single().data
        assertEquals("addclassificationevent", event["type"])
        assertEquals(ClassificationDimensionId.PROCESS_AREA, event["dimension"])
    }

    @Test
    fun `non-owner cannot change case classifications`() {
        val visitor = User(id = 11L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        `when`(cases.findWithoutCauses("hash")).thenReturn(RcaCase(id = 3L, caseName = "Case", ownerId = 10L))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            ClassificationController(classifications, cases, users, CaseEventStream(0L))
                .createClassification("hash", input(ClassificationDimensionId.CAUSE_CLASS, "Process"))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `anonymous visitor must log in to change classifications`() {
        val exception = assertThrows<ResponseStatusException> {
            ClassificationController(classifications, cases, users, CaseEventStream(0L))
                .createClassification("hash", input(ClassificationDimensionId.CAUSE_CLASS, "Process"))
        }

        assertEquals(401, exception.statusCode.value())
    }

    @Test
    fun `classification edit stores the dimension of the request`() {
        setOwnerSession()
        `when`(classifications.update(3L, 25L, 1, "Location", "L", "Explanation")).thenReturn(1)

        ClassificationController(classifications, cases, users, CaseEventStream(0L))
            .updateClassification("hash", 25L, input(ClassificationDimensionId.CAUSE_CLASS, "Location", "L"))

        verify(classifications).update(3L, 25L, 1, "Location", "L", "Explanation")
    }

    @Test
    fun `editing an unknown classification is not found`() {
        setOwnerSession()

        val exception = assertThrows<ResponseStatusException> {
            ClassificationController(classifications, cases, users, CaseEventStream(0L))
                .updateClassification("hash", 99L, input(ClassificationDimensionId.CAUSE_CLASS, "Location"))
        }

        assertEquals(404, exception.statusCode.value())
    }

    @Test
    fun `deleting a classification in use is a conflict`() {
        setOwnerSession()
        `when`(classifications.findById(25L)).thenReturn(
            Classification(
                id = 25L,
                name = "Used",
                explanation = "",
                abbreviation = "",
                rcaCase = RcaCase(id = 3L, caseName = "Case"),
                creatorId = 10L,
                classificationDimension = 1,
            ),
        )
        `when`(classifications.delete(3L, 25L)).thenThrow(DataIntegrityViolationException("referenced"))

        val exception = assertThrows<ResponseStatusException> {
            ClassificationController(classifications, cases, users, CaseEventStream(0L)).deleteClassification("hash", 25L)
        }

        assertEquals(409, exception.statusCode.value())
    }

    private fun input(dimension: ClassificationDimensionId, name: String, abbreviation: String = "P") =
        ClassificationInput(dimension, name, abbreviation, "Explanation")

    private fun setOwnerSession(): User {
        val owner = User(id = 10L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        `when`(cases.findWithoutCauses("hash")).thenReturn(RcaCase(id = 3L, caseName = "Case", ownerId = 10L))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, emptyList())
        return owner
    }
}
