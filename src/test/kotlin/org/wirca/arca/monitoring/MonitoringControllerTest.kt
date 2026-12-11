package org.wirca.arca.monitoring

import jakarta.servlet.http.HttpServletRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.springframework.context.support.StaticMessageSource
import org.mockito.Mockito.`when`
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.ui.ExtendedModelMap
import org.wirca.arca.cause.StatusOfCause
import org.wirca.arca.cause.StatusOfCorrection
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class MonitoringControllerTest {
    private val messages = StaticMessageSource().apply { setUseCodeAsDefaultMessage(true) }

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
    fun `monitoring results include only cases that the visitor may view`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        `when`(cases.findAllById(listOf(7L, 8L))).thenReturn(
            listOf(RcaCase(id = 7L, isCasePublic = true), RcaCase(id = 8L, isCasePublic = false, ownerId = 1L)),
        )
        val model = ExtendedModelMap()

        assertEquals(
            "MonitoringController/causesAndCorrections",
            MonitoringController(repository, users, cases, messages)
                .causesAndCorrections("causes,", "7,8,", false, "1,", "", model),
        )
        assertEquals(true, model.getAttribute("showCauses"))
        verify(repository).findCauses(setOf(7L), listOf(1), null)
    }

    @Test
    fun `all cases combines current user cases and public cases`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 9L, email = "user@example.com", name = "User", password = "secret", caseIds = sortedSetOf(2L))
        `when`(users.findByEmail("user@example.com")).thenReturn(Optional.of(user))
        `when`(repository.findPublicCaseIds()).thenReturn(listOf(3L))
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken("user@example.com", null, emptyList())
        MonitoringController(repository, users, mock(RcaCaseRepository::class.java), messages).causesAndCorrections(
            "causes,", "", true, "", "", ExtendedModelMap(),
        )
        verify(repository).findCauses(setOf(2L, 3L), emptyList(), 9L)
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
        val controller = MonitoringController(repository, users, mock(RcaCaseRepository::class.java), messages)

        assertTrue(controller.legacyChangeCauseStatus(4L, "FIXED"))
        assertTrue(controller.legacyChangeCorrectionStatus(5L, "IMPLEMENTED"))
    }

    @Test
    fun `legacy monitoring csv URL selects the existing csv export response`() {
        val repository = mock(MonitoringRepository::class.java)
        val mvc = MockMvcBuilders.standaloneSetup(
            MonitoringController(repository, mock(UserRepository::class.java), mock(RcaCaseRepository::class.java), messages),
        ).build()

        mvc.perform(
            get("/MonitoringController/causesAndCorrections")
                .param("csvExport", "true")
                .param("whatToShow", "causes"),
        )
            .andExpect(status().isOk)
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("arca-monitoring.csv")))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().string("monitoring.causeName;monitoring.relatedCase;monitoring.status;monitoring.score;\n"))
    }

    private fun controller() = MonitoringController(
        mock(MonitoringRepository::class.java),
        mock(UserRepository::class.java),
        mock(RcaCaseRepository::class.java),
        messages,
    )
}
