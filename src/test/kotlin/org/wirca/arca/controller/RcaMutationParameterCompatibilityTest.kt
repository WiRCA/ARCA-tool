package org.wirca.arca.controller

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.wirca.arca.casepage.CaseEventStream
import org.wirca.arca.cause.CauseAccess
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.cause.CorrectionController
import org.wirca.arca.cause.CorrectionRepository
import org.wirca.arca.cause.RelationController
import org.wirca.arca.cause.RelationRepository
import org.wirca.arca.classification.CauseClassificationController
import org.wirca.arca.classification.ClassificationPairRepository
import org.wirca.arca.user.UserRepository

class RcaMutationParameterCompatibilityTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `addRelation binds Spring and legacy request parameter names`() {
        val causes = mock(CauseRepository::class.java)
        val relations = mock(RelationRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(11L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(relations.createByCauseIds(11L, 12L)).thenReturn(1)
        val mvc = MockMvcBuilders.standaloneSetup(
            RelationController(causes, relations, users, CaseEventStream(0L)),
        ).build()

        mvc.perform(post("/CauseController/addRelation").param("fromId", "11").param("toID", "12"))
            .andExpect(status().isOk)
        mvc.perform(post("/CauseController/addRelation").param("causeId", "11").param("toId", "12"))
            .andExpect(status().isOk)
        mvc.perform(
            post("/CauseController/addRelation")
                .param("fromId", "11")
                .param("causeId", "13")
                .param("toID", "12"),
        ).andExpect(status().isBadRequest)
        mvc.perform(post("/CauseController/addRelation").param("fromId", "11"))
            .andExpect(status().isBadRequest)

        verify(relations, org.mockito.Mockito.times(2)).createByCauseIds(11L, 12L)
    }

    @Test
    fun `addCorrection binds Spring and legacy cause parameter names`() {
        val causes = mock(CauseRepository::class.java)
        val corrections = mock(CorrectionRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(corrections.createForCause(12L, "Fix", "Description")).thenReturn(20L)
        val mvc = MockMvcBuilders.standaloneSetup(
            CorrectionController(corrections, users, causes, CaseEventStream(0L)),
        ).build()

        mvc.perform(
            post("/CauseController/addCorrection")
                .param("toId", "12")
                .param("name", "Fix")
                .param("description", "Description"),
        ).andExpect(status().isOk)
        mvc.perform(
            post("/CauseController/addCorrection")
                .param("causeId", "12")
                .param("name", "Fix")
                .param("description", "Description"),
        ).andExpect(status().isOk)
        mvc.perform(
            post("/CauseController/addCorrection")
                .param("toId", "12")
                .param("causeId", "13")
                .param("name", "Fix")
                .param("description", "Description"),
        ).andExpect(status().isBadRequest)
        mvc.perform(
            post("/CauseController/addCorrection")
                .param("name", "Fix")
                .param("description", "Description"),
        ).andExpect(status().isBadRequest)

        verify(corrections, org.mockito.Mockito.times(2)).createForCause(12L, "Fix", "Description")
    }

    @Test
    fun `setClassifications binds current and legacy payload names and requires one`() {
        val causes = mock(CauseRepository::class.java)
        val pairs = mock(ClassificationPairRepository::class.java)
        val users = mock(UserRepository::class.java)
        `when`(causes.findAccess(12L)).thenReturn(CauseAccess(3L, 10L, true, 10L, false, anonymousEditing = true))
        `when`(pairs.replaceForCause(12L, listOf(1L to 2L))).thenReturn(true)
        `when`(pairs.replaceForCause(12L, listOf(3L to 4L))).thenReturn(true)
        `when`(pairs.replaceForCause(12L, emptyList())).thenReturn(true)
        `when`(pairs.findByCauseId(12L)).thenReturn(emptyList())
        val mvc = MockMvcBuilders.standaloneSetup(
            CauseClassificationController(causes, pairs, users, CaseEventStream(0L)),
        ).build()

        mvc.perform(post("/CauseController/setClassifications").param("causeId", "12").param("classifications", "1:2"))
            .andExpect(status().isOk)
        mvc.perform(post("/CauseController/setClassifications").param("causeId", "12").param("rawClassifications", "3:4"))
            .andExpect(status().isOk)
        mvc.perform(
            post("/CauseController/setClassifications")
                .param("causeId", "12")
                .param("classifications", "1:2")
                .param("rawClassifications", "3:4"),
        ).andExpect(status().isBadRequest)
        mvc.perform(post("/CauseController/setClassifications").param("causeId", "12").param("classifications", ""))
            .andExpect(status().isOk)
        val missingPayload = mvc.perform(post("/CauseController/setClassifications").param("causeId", "12"))
            .andExpect(status().isBadRequest)
            .andReturn()

        assertEquals(400, missingPayload.response.status)
        verify(pairs).replaceForCause(12L, listOf(1L to 2L))
        verify(pairs).replaceForCause(12L, listOf(3L to 4L))
        verify(pairs).replaceForCause(12L, emptyList())
    }
}
