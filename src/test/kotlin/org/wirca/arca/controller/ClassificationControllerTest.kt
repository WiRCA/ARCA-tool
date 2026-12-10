package org.wirca.arca.controller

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
import org.wirca.arca.rca.ClassificationCaseAccess
import org.wirca.arca.rca.Classification
import org.wirca.arca.rca.ClassificationRepository
import org.wirca.arca.rca.RcaCase
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class ClassificationControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `case owner can create classification using the legacy contract`() {
        val classifications = mock(ClassificationRepository::class.java)
        val users = mock(UserRepository::class.java)
        val owner = setOwnerSession(classifications, users)
        `when`(classifications.create(3L, 10L, 1, "Process", "P", "Explanation")).thenReturn(25L)
        val events = CaseEventStream(0L)

        val response = ClassificationController(classifications, users, events)
            .createClassification(3L, 1, "Process", "P", "Explanation")

        assertEquals(mapOf("success" to true, "id" to 25L), response)
        verify(classifications).create(3L, owner.id!!, 1, "Process", "P", "Explanation")
        assertEquals("addclassificationevent", events.awaitEvents(3L, 0L, 0L).single().data["type"])
    }

    @Test
    fun `non-owner cannot change case classifications`() {
        val classifications = mock(ClassificationRepository::class.java)
        val users = mock(UserRepository::class.java)
        val visitor = User(id = 11L, email = "visitor@example.com", name = "Visitor", password = "hash")
        `when`(users.findByEmail(visitor.email)).thenReturn(Optional.of(visitor))
        `when`(classifications.findCaseAccess(3L)).thenReturn(ClassificationCaseAccess(10L))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(visitor.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            ClassificationController(classifications, users, CaseEventStream(0L))
                .createClassification(3L, 1, "Process", "P", "Explanation")
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `classification edit enforces the selected type and case`() {
        val classifications = mock(ClassificationRepository::class.java)
        val users = mock(UserRepository::class.java)
        setOwnerSession(classifications, users)
        `when`(classifications.update(3L, 25L, 2, "Location", "L", "Explanation")).thenReturn(1)

        assertEquals(
            mapOf("success" to true),
            ClassificationController(classifications, users, CaseEventStream(0L))
                .editClassification(3L, 25L, 2, "Location", "L", "Explanation"),
        )

        verify(classifications).update(3L, 25L, 2, "Location", "L", "Explanation")
    }

    @Test
    fun `classification deletion returns legacy in-use error`() {
        val classifications = mock(ClassificationRepository::class.java)
        val users = mock(UserRepository::class.java)
        setOwnerSession(classifications, users)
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

        assertEquals(
            mapOf("error" to "The classification is in use."),
            ClassificationController(classifications, users, CaseEventStream(0L)).removeClassification(3L, 25L),
        )
    }

    private fun setOwnerSession(
        classifications: ClassificationRepository,
        users: UserRepository,
    ): User {
        val owner = User(id = 10L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        `when`(classifications.findCaseAccess(3L)).thenReturn(ClassificationCaseAccess(10L))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, emptyList())
        return owner
    }
}
