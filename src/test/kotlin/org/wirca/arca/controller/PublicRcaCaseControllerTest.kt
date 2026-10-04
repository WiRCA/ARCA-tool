package org.wirca.arca.controller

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
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.ui.ExtendedModelMap
import org.springframework.ui.Model
import org.springframework.web.server.ResponseStatusException
import jakarta.servlet.http.HttpServletRequest
import org.wirca.arca.rca.CompanySize
import org.wirca.arca.rca.Cause
import org.wirca.arca.rca.CauseRepository
import org.wirca.arca.rca.Classification
import org.wirca.arca.rca.RcaCase
import org.wirca.arca.rca.RcaCaseController
import org.wirca.arca.rca.RcaCaseCreationService
import org.wirca.arca.rca.RcaCaseForm
import org.wirca.arca.rca.RcaCaseGraphBootstrapData
import org.wirca.arca.rca.RcaCaseGraphBootstrapService
import org.wirca.arca.rca.RcaCaseRepository
import org.wirca.arca.rca.RcaCaseType
import org.wirca.arca.user.InvitationRepository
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
        val csrfToken = mock(CsrfToken::class.java)
        `when`(csrfToken.token).thenReturn("test-csrf-token")
        `when`(csrfToken.headerName).thenReturn("X-CSRF-TOKEN")
        val eventStream = CaseEventStream().apply {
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
        val view = controller.show("public-hash", model, csrfRequest(csrfToken))

        assertEquals("PublicRcaCaseController/show", view)
        assertEquals(publicCase, model.getAttribute("rcaCase"))
        assertEquals(false, model.getAttribute("canManageCase"))
        assertEquals(false, model.getAttribute("canInteractWithGraph"))
        assertEquals("test-csrf-token", model.getAttribute("csrfToken"))
        assertEquals("X-CSRF-TOKEN", model.getAttribute("csrfHeaderName"))
        val graphBootstrap = model.getAttribute("graphBootstrap") as RcaCaseGraphBootstrapData
        assertEquals(20L, graphBootstrap.rootNodeId)
        assertEquals("20", graphBootstrap.graphJson.single().id)
        assertTrue(graphBootstrap.graphJson.single().data.isRootNode)
        assertEquals(1L, graphBootstrap.lastReceived)
        assertEquals(30L, graphBootstrap.classifications.getValue("30").id)
        assertEquals("Unused classification", graphBootstrap.classifications.getValue("30").title)
        assertEquals(2, graphBootstrap.classifications.getValue("30").dimension)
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
            .exportCsv("csv-case")

        assertEquals(HttpStatus.OK, response.statusCode)
        assertEquals("attachment; filename=\"csv-case.csv\"", response.headers.getFirst("Content-Disposition"))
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
            .exportCsv("private-hash")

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

        val view = controller.show("private-hash", ExtendedModelMap(), csrfRequest())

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
            request.getSession(false)!!.getAttribute(org.wirca.arca.config.PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH),
        )
    }

    @Test
    fun `login success returns to encoded local case path or signed in home`() {
        val handler = org.wirca.arca.config.PrivateCaseLoginSuccessHandler()
        val authentication = UsernamePasswordAuthenticationToken("user@example.com", null)
        val request = MockHttpServletRequest().apply {
            contextPath = "/arca"
            getSession(true)!!.setAttribute(
                org.wirca.arca.config.PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH,
                "https://example.org/path",
            )
        }
        val response = MockHttpServletResponse()

        handler.onAuthenticationSuccess(request, response, authentication)

        assertEquals("/arca/https:%2F%2Fexample.org%2Fpath", response.redirectedUrl)
        assertEquals(
            null,
            request.getSession(false)!!.getAttribute(org.wirca.arca.config.PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH),
        )

        val noCaseRequest = MockHttpServletRequest().apply { contextPath = "/arca" }
        val noCaseResponse = MockHttpServletResponse()
        handler.onAuthenticationSuccess(noCaseRequest, noCaseResponse, authentication)
        assertEquals("/arca/user", noCaseResponse.redirectedUrl)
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
        val view = controller.show("owner-hash", model, csrfRequest())

        assertEquals("PublicRcaCaseController/show", view)
        assertEquals(privateCase, model.getAttribute("rcaCase"))
        assertEquals(true, model.getAttribute("canManageCase"))
        assertEquals(true, model.getAttribute("canInteractWithGraph"))
        assertEquals(
            2L,
            (model.getAttribute("graphBootstrap") as RcaCaseGraphBootstrapData).currentUser,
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
        val invitationRepository = mock(InvitationRepository::class.java)
        val causeRepository = mock(CauseRepository::class.java)
        val controller = RcaCaseController(repository, userRepository, invitationRepository)
        val creationService = RcaCaseCreationService(repository, causeRepository, userRepository)
        controller.configureCreationService(creationService)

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

        assertEquals("redirect:/rcacases", result)
        assertTrue(owner.caseIds.contains(55L))
        verify(userRepository).save(owner)
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `case collaborator can edit a shared case`() {
        val repository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val invitationRepository = mock(InvitationRepository::class.java)
        val controller = RcaCaseController(repository, userRepository, invitationRepository)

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

        `when`(repository.findById(50L)).thenReturn(sharedCase)
        `when`(userRepository.findByEmail("collab@example.com")).thenReturn(Optional.of(collaborator))
        SecurityContextHolder.getContext().authentication = UsernamePasswordAuthenticationToken(
            collaborator.email,
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

        val model: Model = ExtendedModelMap()
        val view = controller.edit(50L, model)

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
            mock(InvitationRepository::class.java),
        )
        val privateCase = RcaCase(
            id = 51L,
            caseName = "Private case",
            URLHash = "private-hash",
            isCasePublic = false,
            ownerId = 99L,
        )
        `when`(repository.findById(51L)).thenReturn(privateCase)

        val exception = assertThrows(ResponseStatusException::class.java) {
            controller.updateCase(
                51L,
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
        `when`(repository.findById(52L)).thenReturn(rcaCase)
        `when`(users.findByEmail(owner.email)).thenReturn(Optional.of(owner))
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(owner.email, null, listOf(SimpleGrantedAuthority("ROLE_USER")))
        val controller = RcaCaseController(repository, users, mock(InvitationRepository::class.java))

        val editModel = ExtendedModelMap()
        controller.edit(52L, editModel)
        assertEquals(true, (editModel.getAttribute("form") as RcaCaseForm).isMultinational)

        controller.updateCase(52L, RcaCaseForm(caseName = "International case", isMultinational = false), ExtendedModelMap())

        assertEquals(false, rcaCase.isMultinational)
        verify(repository).update(rcaCase)
    }

    @Test
    fun `create case fails when no authenticated user is present`() {
        SecurityContextHolder.clearContext()

        val rcaCaseRepository = mock(RcaCaseRepository::class.java)
        val userRepository = mock(UserRepository::class.java)
        val controller = RcaCaseController(rcaCaseRepository, userRepository, mock(InvitationRepository::class.java))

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
        val controller = RcaCaseController(rcaCaseRepository, userRepository, mock(InvitationRepository::class.java))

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
        eventStream: CaseEventStream = CaseEventStream(),
    ) = PublicRcaCaseController(
        repository,
        userRepository,
        messageSource,
        RcaCaseGraphBootstrapService(),
        eventStream,
    )

    private fun csrfRequest(token: CsrfToken? = null): HttpServletRequest =
        MockHttpServletRequest().also { request ->
            if (token != null) request.setAttribute("_csrf", token)
        }
}
