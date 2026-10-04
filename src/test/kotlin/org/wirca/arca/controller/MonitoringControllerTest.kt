package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.ui.ExtendedModelMap
import org.wirca.arca.rca.StatusOfCause
import org.wirca.arca.rca.StatusOfCorrection
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class MonitoringControllerTest {
    @AfterEach
    fun clearContext() = SecurityContextHolder.clearContext()

    @Test
    fun `monitoring index exposes cause and correction statuses`() {
        val controller = controller()
        val model = ExtendedModelMap()
        assertEquals("MonitoringController/index", controller.index(mock(HttpServletRequest::class.java), model))
        assertEquals(StatusOfCause.entries, model.getAttribute("causeStatuses"))
    }

    @Test
    fun `monitoring results filters selected cause statuses`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val controller = MonitoringController(repository, users, mock(RcaCaseRepository::class.java))
        `when`(repository.findCauses(setOf(7L), listOf(1))).thenReturn(emptyList())
        val model = ExtendedModelMap()

        assertEquals(
            "MonitoringController/causesAndCorrections",
            controller.causesAndCorrections(listOf("causes"), listOf(7L), false, listOf(1), emptyList(), model),
        )
        assertEquals(true, model.getAttribute("showCauses"))
    }

    @Test
    fun `all cases combines current user cases and public cases`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 9L, email = "user@example.com", name = "User", password = "secret", caseIds = sortedSetOf(2L))
        `when`(users.findByEmail("user@example.com")).thenReturn(Optional.of(user))
        `when`(repository.findPublicCaseIds()).thenReturn(listOf(3L))
        `when`(repository.findCauses(setOf(2L, 3L), emptyList())).thenReturn(emptyList())
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken("user@example.com", null)
        MonitoringController(repository, users, mock(RcaCaseRepository::class.java)).causesAndCorrections(
            listOf("causes"), emptyList(), true, emptyList(), emptyList(), ExtendedModelMap(),
        )
    }

    @Test
    fun `legacy status actions accept Play query parameter names and enum values`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 9L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.updateCauseStatus(4L, StatusOfCause.FIXED, 9L)).thenReturn(1)
        `when`(repository.updateCorrectionStatus(5L, StatusOfCorrection.IMPLEMENTED, 9L)).thenReturn(1)
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())
        val controller = MonitoringController(repository, users, mock(RcaCaseRepository::class.java))

        assertTrue(controller.legacyChangeCauseStatus(4L, "FIXED"))
        assertTrue(controller.legacyChangeCorrectionStatus(5L, "IMPLEMENTED"))
    }

    @Test
    fun `legacy monitoring csv URL selects the existing csv export response`() {
        val repository = mock(MonitoringRepository::class.java)
        `when`(repository.findCauses(emptySet(), emptyList())).thenReturn(emptyList())
        val mvc = MockMvcBuilders.standaloneSetup(
            MonitoringController(repository, mock(UserRepository::class.java), mock(RcaCaseRepository::class.java)),
        ).build()

        mvc.perform(
            get("/MonitoringController/causesAndCorrections")
                .param("csvExport", "true")
                .param("whatToShow", "causes"),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("arca-monitoring.csv")))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().string("Cause name;Related case;Status;Score\n"))
    }

    private fun controller() = MonitoringController(
        mock(MonitoringRepository::class.java),
        mock(UserRepository::class.java),
        mock(RcaCaseRepository::class.java),
    )
}
