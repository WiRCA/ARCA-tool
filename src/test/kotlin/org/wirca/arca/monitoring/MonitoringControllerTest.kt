package org.wirca.arca.monitoring

import jakarta.servlet.http.HttpServletRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.assertThrows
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
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.model.CauseStatusChange
import org.wirca.arca.api.model.CorrectionStatusChange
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
    fun `the cases of the user can be chosen, and a visitor has none`() {
        val users = mock(UserRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        val controller = controller(users = users, cases = cases)
        val user = User(id = 9L, email = "user@example.com", name = "User", password = "secret", caseIds = sortedSetOf(2L, 3L))
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(cases.findAllById(user.caseIds)).thenReturn(
            listOf(RcaCase(id = 3L, caseName = "Shared", ownerId = 1L), RcaCase(id = 2L, caseName = "Own", ownerId = 9L)),
        )
        val request = mock(HttpServletRequest::class.java)

        val visitorModel = ExtendedModelMap()
        assertEquals("MonitoringController/index", controller.index(request, visitorModel))
        assertEquals(emptyList<MonitoredCase>(), visitorModel.getAttribute("cases"))

        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(user.email, null, emptyList())
        val model = ExtendedModelMap()
        controller.index(request, model)
        assertEquals(listOf(MonitoredCase(2L, "Own", mine = true), MonitoredCase(3L, "Shared", mine = false)), model.getAttribute("cases"))
    }

    @Test
    fun `monitoring results include only cases that the visitor may view`() {
        val repository = mock(MonitoringRepository::class.java)
        val cases = mock(RcaCaseRepository::class.java)
        `when`(cases.findAllById(listOf(7L, 8L))).thenReturn(
            listOf(RcaCase(id = 7L, isCasePublic = true), RcaCase(id = 8L, isCasePublic = false, ownerId = 1L)),
        )
        val controller = apiController(repository, mock(UserRepository::class.java), cases)

        controller.listMonitoredCauses(listOf(7L, 8L), listOf(StatusOfCause.DETECTED))
        controller.listMonitoredCorrections(listOf(7L, 8L), null)

        verify(repository).findCauses(setOf(7L), listOf(StatusOfCause.DETECTED), null)
        verify(repository).findCorrections(setOf(7L), emptyList(), null)
    }

    @Test
    fun `all cases combines current user cases and public cases`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 9L, email = "user@example.com", name = "User", password = "secret", caseIds = sortedSetOf(2L))
        `when`(users.findByEmail("user@example.com")).thenReturn(Optional.of(user))
        `when`(repository.findPublicCaseIds()).thenReturn(listOf(3L))
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken("user@example.com", null, emptyList())
        controller(repository, users).exportCsv(listOf("causes"), emptyList(), true, emptyList(), emptyList())
        verify(repository).findCauses(setOf(2L, 3L), emptyList(), null)
    }

    @Test
    fun `case owner changes statuses by name`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 9L, email = "owner@example.com", name = "Owner", password = "hash")
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        `when`(repository.updateCauseStatus(4L, StatusOfCause.FIXED, 9L)).thenReturn(1)
        `when`(repository.updateCorrectionStatus(5L, StatusOfCorrection.IMPLEMENTED, 9L)).thenReturn(1)
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())
        val controller = apiController(repository, users)

        controller.setCauseStatus(4L, CauseStatusChange(StatusOfCause.FIXED))
        controller.setCorrectionStatus(5L, CorrectionStatusChange(StatusOfCorrection.IMPLEMENTED))

        verify(repository).updateCauseStatus(4L, StatusOfCause.FIXED, 9L)
        verify(repository).updateCorrectionStatus(5L, StatusOfCorrection.IMPLEMENTED, 9L)
    }

    @Test
    fun `status of a cause in a case of someone else is not changed`() {
        val repository = mock(MonitoringRepository::class.java)
        val users = mock(UserRepository::class.java)
        val user = User(id = 9L, email = "member@example.com", name = "Member", password = "hash")
        `when`(users.findByEmail(user.email)).thenReturn(Optional.of(user))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(user.email, null, emptyList())

        val exception = assertThrows<ResponseStatusException> {
            apiController(repository, users).setCauseStatus(4L, CauseStatusChange(StatusOfCause.FIXED))
        }

        assertEquals(403, exception.statusCode.value())
    }

    @Test
    fun `monitoring results can be exported as csv`() {
        val mvc = MockMvcBuilders.standaloneSetup(controller()).build()

        mvc.perform(get("/monitoring/causes-and-corrections/export.csv").param("whatToShow", "causes"))
            .andExpect(status().isOk)
            .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("arca-monitoring.csv")))
            .andExpect(content().contentType("text/csv"))
            .andExpect(content().string("monitoring.causeName;monitoring.relatedCase;monitoring.status;monitoring.score;\n"))
    }

    private fun controller(
        repository: MonitoringRepository = mock(MonitoringRepository::class.java),
        users: UserRepository = mock(UserRepository::class.java),
        cases: RcaCaseRepository = mock(RcaCaseRepository::class.java),
    ) = MonitoringController(repository, MonitoredCases(repository, users, cases), users, cases, messages)

    private fun apiController(
        repository: MonitoringRepository,
        users: UserRepository,
        cases: RcaCaseRepository = mock(RcaCaseRepository::class.java),
    ) = MonitoringApiController(repository, MonitoredCases(repository, users, cases), cases, users, messages)
}
