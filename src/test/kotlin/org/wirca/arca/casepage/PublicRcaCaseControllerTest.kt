package org.wirca.arca.casepage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.AfterEach
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.springframework.http.HttpStatus
import org.springframework.context.support.StaticMessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.ui.ExtendedModelMap
import org.springframework.ui.Model
import org.springframework.web.server.ResponseStatusException
import jakarta.servlet.http.HttpServletRequest
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.classification.Classification
import org.wirca.arca.classification.ClassificationDimensionId
import org.wirca.arca.classification.ClassificationRepository
import org.wirca.arca.rcacase.CompanySize
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseController
import org.wirca.arca.rcacase.RcaCaseCreationService
import org.wirca.arca.rcacase.RcaCaseForm
import org.wirca.arca.rcacase.RcaCaseGraphBootstrapData
import org.wirca.arca.rcacase.RcaCaseGraphBootstrapService
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.RcaCaseType
import org.wirca.arca.user.PrivateCaseLoginSuccessHandler
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.util.Optional

class PublicRcaCaseControllerTest {
    @AfterEach
    fun clearSecurityContext() {
        SecurityContextHolder.clearContext()
        LocaleContextHolder.resetLocaleContext()
    }


    @Test
    fun `public RCA case is visible without authentication`() {
        SecurityContextHolder.clearContext()

        val repository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val eventStream = CaseEventStream(0L).apply {
            publish(10L, mapOf("type" to "changed"))
        }
        val controller = publicController(repository, userRepository, eventStream = eventStream)

        val publicCase = RcaCase(
            id = 10L,
            caseName = "Public case",
            URLHash = "public-hash",
            caseTypeValue = RcaCaseType.OTHER,
            companySizeValue = CompanySize.MORE,
            description = "Public description",
            caseGoals = "Goal",
            companyName = "Example Co",
            companyProducts = "Product",
            isCasePublic = true,
            ownerId = 1L,
        )
        val root = Cause(id = 20L, name = "Root cause", rcaCase = publicCase)
        publicCase.problem = root
        publicCase.causes.add(root)
        val unusedClassification = Classification(
            id = 30L,
            name = "Unused classification",
            explanation = "Available but not yet assigned",
            abbreviation = "UC",
            rcaCase = publicCase,
            creatorId = 1L,
            classificationDimension = 2,
        )

        `when`(repository.findIdByURLHash("public-hash")).thenReturn(10L)
        `when`(repository.getRcaCase("public-hash")).thenReturn(publicCase)
        `when`(repository.getClassificationsByCaseId(10L)).thenReturn(listOf(unusedClassification))

        val model: Model = ExtendedModelMap()
        val view = controller.show("public-hash", model, pageRequest())

        assertEquals("PublicRcaCaseController/show", view)
        assertEquals(publicCase, model.getAttribute("rcaCase"))
        assertEquals(false, model.getAttribute("canManageCase"))
        val graphBootstrap = model.getAttribute("graph") as RcaCaseGraphBootstrapData
        assertEquals(20L, graphBootstrap.rootNodeId)
        assertEquals("20", graphBootstrap.graphJson.single().id)
        assertTrue(graphBootstrap.graphJson.single().data.isRootNode)
        assertEquals(1L, graphBootstrap.lastReceived)
        assertEquals(30L, graphBootstrap.classifications.getValue("30").id)
        assertEquals("Unused classification", graphBootstrap.classifications.getValue("30").title)
        assertEquals(ClassificationDimensionId.PROCESS_AREA, graphBootstrap.classifications.getValue("30").dimension)
        assertEquals("UC", graphBootstrap.classifications.getValue("30").abbreviation)
        assertEquals("Available but not yet assigned", graphBootstrap.classifications.getValue("30").explanation)
        assertEquals(null, graphBootstrap.currentUser)
        verify(repository).getClassificationsByCaseId(10L)
    }

    @Test
    fun `public RCA case CSV is downloadable without authentication`() {
        SecurityContextHolder.clearContext()
        LocaleContextHolder.setLocale(java.util.Locale.ENGLISH)
        val repository = mock(RcaCaseRepository::class.java)
        val messageSource = StaticMessageSource().apply {
            addMessage("rcaCase.csv.caseName", java.util.Locale.ENGLISH, "RCA case")
            addMessage("rcaCase.csv.causeID", java.util.Locale.ENGLISH, "Cause ID")
            addMessage("rcaCase.csv.causeName", java.util.Locale.ENGLISH, "Cause name")
            addMessage("rcaCase.csv.causedById", java.util.Locale.ENGLISH, "Sub causes")
            addMessage("rcaCase.csv.relations", java.util.Locale.ENGLISH, "Relations")
        }
        val rcaCase = RcaCase(
            id = 10L,
            caseName = "CSV case",
            URLHash = "csv-case",
            isCasePublic = true,
            ownerId = 1L,
        )
        `when`(repository.getRcaCase("csv-case")).thenReturn(rcaCase)

        val response = publicController(repository, mock(UserRepository::class.java), messageSource)
            .exportCsv("csv-case", pageRequest())

        assertEquals(HttpStatus.OK, response.statusCode)
        assertTrue(response.headers.getFirst("Content-Disposition")!!.contains("CSV-case.csv"))
        assertTrue(response.body!!.contains("\"RCA case\";\"CSV case\""))
    }

    @Test
    fun `private RCA case CSV redirects anonymous visitors`() {
        SecurityContextHolder.clearContext()
        val repository = mock(RcaCaseRepository::class.java)
        `when`(repository.getRcaCase("private-hash")).thenReturn(
            RcaCase(id = 11L, caseName = "Private", URLHash = "private-hash", ownerId = 2L),
        )

        val response = publicController(repository, mock(UserRepository::class.java))
            .exportCsv("private-hash", pageRequest())

        assertEquals(HttpStatus.FOUND, response.statusCode)
        assertEquals("/", response.headers.location?.path)
    }

    @Test
    fun `private RCA case redirects anonymous visitors`() {
        SecurityContextHolder.clearContext()

        val repository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = publicController(repository, userRepository)

        val privateCase = RcaCase(
            id = 11L,
            caseName = "Private case",
            URLHash = "private-hash",
            caseTypeValue = RcaCaseType.SOFT,
            companySizeValue = CompanySize.TEN,
            description = "Private description",
            caseGoals = "Goal",
            companyName = "Hidden Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 2L,
        )

        `when`(repository.getRcaCase("private-hash")).thenReturn(privateCase)

        val view = controller.show("private-hash", ExtendedModelMap(), pageRequest())

        assertEquals("redirect:/", view)
    }

    @Test
    fun `anonymous private case access saves only the case hash for login return`() {
        SecurityContextHolder.clearContext()
        val repository = mock(RcaCaseRepository::class.java)
        `when`(repository.getRcaCase("private-hash")).thenReturn(
            RcaCase(id = 11L, caseName = "Private", URLHash = "private-hash", ownerId = 2L),
        )
        val request = MockHttpServletRequest()

        val view = publicController(repository, mock(UserRepository::class.java))
            .show("private-hash", ExtendedModelMap(), request)

        assertEquals("redirect:/", view)
        assertEquals(
            "private-hash",
            request.getSession(false)!!.getAttribute(PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH),
        )
    }

    @Test
    fun `login success returns to encoded local case path or signed in home`() {
        val handler = PrivateCaseLoginSuccessHandler()
        val authentication = UsernamePasswordAuthenticationToken("user@example.com", null)
        val request = MockHttpServletRequest().apply {
            contextPath = "/arca"
            getSession(true)!!.setAttribute(
                PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH,
                "https://example.org/path",
            )
        }
        val response = MockHttpServletResponse()

        handler.onAuthenticationSuccess(request, response, authentication)

        assertEquals("/arca/cases/https:%2F%2Fexample.org%2Fpath", response.redirectedUrl)
        assertEquals(
            null,
            request.getSession(false)!!.getAttribute(PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH),
        )

        val noCaseRequest = MockHttpServletRequest().apply { contextPath = "/arca" }
        val noCaseResponse = MockHttpServletResponse()
        handler.onAuthenticationSuccess(noCaseRequest, noCaseResponse, authentication)
        assertEquals("/arca/cases", noCaseResponse.redirectedUrl)
    }

    @Test
    fun `private RCA case is accessible to the owner`() {
        val repository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = publicController(repository, userRepository)

        val owner = User(
            id = 2L,
            email = "owner@example.com",
            name = "Owner",
            password = "secret",
            caseIds = sortedSetOf(),
        )

        val privateCase = RcaCase(
            id = 12L,
            caseName = "Owner case",
            URLHash = "owner-hash",
            caseTypeValue = RcaCaseType.HR,
            companySizeValue = CompanySize.HUNDRED,
            description = "Owner description",
            caseGoals = "Goal",
            companyName = "Owner Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 2L,
        )

        `when`(repository.getRcaCase("owner-hash")).thenReturn(privateCase)
        `when`(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner))

        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            owner.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        val model: Model = ExtendedModelMap()
        val view = controller.show("owner-hash", model, pageRequest())

        assertEquals("PublicRcaCaseController/show", view)
        assertEquals(privateCase, model.getAttribute("rcaCase"))
        assertEquals(true, model.getAttribute("canManageCase"))
        assertEquals(
            2L,
            (model.getAttribute("graph") as RcaCaseGraphBootstrapData).currentUser,
        )
    }

    @Test
    fun `creating a case adds the case id to the creator access list`() {
        val repository = object : RcaCaseRepository(mock(JdbcTemplate::class.java)) {
            override fun save(rcaCase: RcaCase): RcaCase {
                rcaCase.id = 55L
                return rcaCase
            }

            override fun update(rcaCase: RcaCase): RcaCase = rcaCase
        }
        val userRepository = mock(UserRepository::class.java)
        val causeRepository = mock(CauseRepository::class.java)
        val creationService = RcaCaseCreationService(
            repository,
            causeRepository,
            userRepository,
            mock(ClassificationRepository::class.java),
        )
        val controller = RcaCaseController(repository, userRepository, creationService)

        val owner = User(
            id = 42L,
            email = "owner@example.com",
            name = "Owner",
            password = "secret",
            caseIds = sortedSetOf(),
        )

        `when`(userRepository.findByEmail("owner@example.com")).thenReturn(Optional.of(owner))
        `when`(causeRepository.createRoot(55L, "Owned case", 42L))
            .thenReturn(Cause(id = 56L, name = "Owned case", creatorId = 42L))
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            owner.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        val result = controller.createCase(
            RcaCaseForm(
                caseName = "Owned case",
                description = "Owned description",
                caseGoals = "Goal",
                companyName = "Example Co",
                companyProducts = "Product",
                caseType = RcaCaseType.OTHER,
                companySize = CompanySize.MORE,
                isCasePublic = false,
            ),
            ExtendedModelMap(),
        )

        assertTrue(result.matches(Regex("redirect:/cases/[0-9a-f-]{36}")))
        assertTrue(owner.caseIds.contains(55L))
        verify(userRepository).addCase(42L, 55L)
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `case collaborator can edit a shared case`() {
        val repository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = RcaCaseController(repository, userRepository, mock(RcaCaseCreationService::class.java))

        val collaborator = User(
            id = 20L,
            email = "collab@example.com",
            name = "Collaborator",
            password = "secret",
            caseIds = sortedSetOf(50L),
        )

        val sharedCase = RcaCase(
            id = 50L,
            caseName = "Shared case",
            URLHash = "shared-hash",
            caseTypeValue = RcaCaseType.SOFT,
            companySizeValue = CompanySize.TEN,
            description = "Shared description",
            caseGoals = "Goal",
            companyName = "Shared Co",
            companyProducts = "Product",
            isCasePublic = false,
            ownerId = 99L,
        )

        `when`(repository.findWithoutCauses("shared-hash")).thenReturn(sharedCase)
        `when`(userRepository.findByEmail("collab@example.com")).thenReturn(Optional.of(collaborator))
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            collaborator.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        val model: Model = ExtendedModelMap()
        val view = controller.edit("shared-hash", model)

        assertEquals("RcaCaseController/edit", view)
        assertEquals(sharedCase, model.getAttribute("rcaCase"))
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `anonymous user cannot update a private case`() {
        SecurityContextHolder.clearContext()

        val repository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = RcaCaseController(
            repository,
            userRepository,
            mock(RcaCaseCreationService::class.java),
        )
        val privateCase = RcaCase(
            id = 51L,
            caseName = "Private case",
            URLHash = "private-hash",
            isCasePublic = false,
            ownerId = 99L,
        )
        `when`(repository.findWithoutCauses("private-hash")).thenReturn(privateCase)

        val exception = assertThrows(ResponseStatusException::class.java) {
            controller.updateCase(
                "private-hash",
                RcaCaseForm(caseName = "Changed name"),
                ExtendedModelMap(),
            )
        }

        assertEquals(HttpStatus.FORBIDDEN, exception.statusCode)
    }

    @Test
    fun `multinational flag is preserved by case edit form and update`() {
        val repository = mock(RcaCaseRepository::class.java)
        val users = mock(UserRepository::class.java)
        val owner = User(id = 9L, email = "owner@example.com", name = "Owner", password = "hash")
        val rcaCase = RcaCase(
            id = 52L,
            caseName = "International case",
            URLHash = "international",
            ownerId = 9L,
            isMultinational = true,
        )
        `when`(repository.findWithoutCauses("international")).thenReturn(rcaCase)
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, listOf(SimpleGrantedAuthority("ROLE_USER")))
        val controller = RcaCaseController(repository, users, mock(RcaCaseCreationService::class.java))

        val editModel = ExtendedModelMap()
        controller.edit("international", editModel)
        assertEquals(true, (editModel.getAttribute("form") as RcaCaseForm).isMultinational)

        controller.updateCase("international", RcaCaseForm(caseName = "International case", isMultinational = false), ExtendedModelMap())

        assertEquals(false, rcaCase.isMultinational)
        verify(repository).updateDetails(rcaCase, withVisibility = true)
    }

    @Test
    fun `create case fails when no authenticated user is present`() {
        SecurityContextHolder.clearContext()

        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, mock(RcaCaseCreationService::class.java))

        val exception = assertThrows(ResponseStatusException::class.java) {
            controller.createCase(
                RcaCaseForm(
                    caseName = "Owned case",
                    description = "Owned description",
                    caseGoals = "Goal",
                    companyName = "Example Co",
                    companyProducts = "Product",
                    caseType = RcaCaseType.OTHER,
                    companySize = CompanySize.MORE,
                    isCasePublic = false,
                ),
                ExtendedModelMap(),
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.statusCode)
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `create case fails when authenticated user does not exist in database`() {
        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, mock(RcaCaseCreationService::class.java))

        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            "missing@example.com",
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )
        `when`(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty())

        val exception = assertThrows(ResponseStatusException::class.java) {
            controller.createCase(
                RcaCaseForm(
                    caseName = "Owned case",
                    description = "Owned description",
                    caseGoals = "Goal",
                    companyName = "Example Co",
                    companyProducts = "Product",
                    caseType = RcaCaseType.OTHER,
                    companySize = CompanySize.MORE,
                    isCasePublic = false,
                ),
                ExtendedModelMap(),
            )
        }

        assertEquals(HttpStatus.UNAUTHORIZED, exception.statusCode)
        SecurityContextHolder.clearContext()
    }

    private fun publicController(
        repository: RcaCaseRepository,
        userRepository: UserRepository,
        messageSource: StaticMessageSource = StaticMessageSource(),
        eventStream: CaseEventStream = CaseEventStream(0L),
    ) = PublicRcaCaseController(
        repository,
        userRepository,
        messageSource,
        RcaCaseGraphBootstrapService(),
        eventStream,
        CasePageAccess(repository, userRepository),
    )

    private fun pageRequest(): HttpServletRequest = MockHttpServletRequest()
}
