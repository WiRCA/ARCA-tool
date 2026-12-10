package org.wirca.arca

import jakarta.servlet.Filter
import org.flywaydb.core.Flyway
import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get as getRequest
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post as postRequest
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import org.wirca.arca.user.InvitationMailer
import org.wirca.arca.user.InvitationRepository
import org.wirca.arca.user.PasswordService
import org.wirca.arca.user.UserRepository
import org.wirca.arca.rca.RcaCaseRepository

/** Runs the whole application, including the security filters, the templates and the database migrations, on H2. */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.maindb.url=jdbc:h2:mem:flow-main;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.userdb.url=jdbc:h2:mem:flow-user;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    ],
)
class ApplicationFlowTest @Autowired constructor(
    context: WebApplicationContext,
    @Qualifier("springSecurityFilterChain") securityFilter: Filter,
    @Qualifier("mainDbJdbcTemplate") private val mainDb: JdbcTemplate,
    @Qualifier("userDbJdbcTemplate") private val userDb: JdbcTemplate,
    @Qualifier("mainDbFlyway") private val mainDbFlyway: Flyway,
    @Qualifier("userDbFlyway") private val userDbFlyway: Flyway,
    private val users: UserRepository,
    private val invitations: InvitationRepository,
    private val cases: RcaCaseRepository,
    private val mailer: InvitationMailer,
    private val passwords: PasswordService,
) {
    private val mvc: MockMvc = MockMvcBuilders.webAppContextSetup(context)
        .addFilters<DefaultMockMvcBuilder>(securityFilter)
        .build()

    @BeforeEach
    fun createSchema() {
        listOf(mainDb to mainDbFlyway, userDb to userDbFlyway).forEach { (db, flyway) ->
            db.execute("DROP ALL OBJECTS")
            flyway.migrate()
        }
    }

    @Test
    fun `anonymous visitors cannot list, open or edit cases through the management pages`() {
        val owner = register("owner@example.com")
        val privateCase = owner.createCase("Secret case", public = false)
        val publicCase = owner.createCase("Open case", public = true)
        val visitor = Browser()

        visitor.get("/rcacases").andExpect(status().is3xxRedirection)
        visitor.get("/user").andExpect(status().is3xxRedirection)
        visitor.get("/rcacases/${publicCase.id}/edit").andExpect(status().is3xxRedirection)
        visitor.post("/rcacases/${publicCase.id}/edit", "caseName" to "Defaced")
        visitor.get("/${privateCase.hash}").andExpect(redirectedUrl("/"))
        visitor.get("/${privateCase.hash}/table").andExpect(redirectedUrl("/"))
        visitor.get("/${privateCase.hash}/update/0").andExpect(status().isUnauthorized)
        visitor.get("/${publicCase.hash}").andExpect(status().isOk)

        assertEquals("Open case", cases.findById(publicCase.id)!!.caseName)
    }

    @Test
    fun `viewing a public case does not give other users rights to manage it`() {
        val publicCase = register("owner@example.com").createCase("Open case", public = true)
        val other = register("other@example.com")

        other.get("/rcacases/${publicCase.id}/edit").andExpect(status().isForbidden)
        other.post("/rcacases/${publicCase.id}/edit", "caseName" to "Defaced").andExpect(status().isForbidden)
        other.get("/rcacases/${publicCase.id}/users").andExpect(status().isForbidden)
        other.post("/rcacases/${publicCase.id}/invite", "invitedEmail" to "x@example.com").andExpect(status().isForbidden)
    }

    @Test
    fun `live updates of a private case tell a lost session apart from missing rights`() {
        val owner = register("owner@example.com")
        val privateCase = owner.createCase("Secret case", public = false)
        val updates = "/${privateCase.hash}/update/0"

        register("other@example.com").get(updates).andExpect(status().isForbidden)

        owner.session = MockHttpSession()
        owner.get(updates).andExpect(status().isUnauthorized)
        owner.get("/${privateCase.hash}").andExpect(redirectedUrl("/"))
        owner.post("/login", "username" to "owner@example.com", "password" to "secret")
            .andExpect(redirectedUrl("/${privateCase.hash}"))
    }

    @Test
    fun `monitoring hides cases that the visitor may not view`() {
        val privateCase = register("owner@example.com").createCase("Secret case", public = false)
        val parameters = "whatToShow=causes&selectedCases=${privateCase.id}&allCases=false"

        listOf(Browser(), register("other@example.com")).forEach { browser ->
            browser.get("/monitoring/causes-and-corrections?$parameters")
                .andExpect(status().isOk).andExpect(content().string(not(containsString("Secret case"))))
            browser.get("/monitoring/causes-and-corrections?$parameters&csvExport=true")
                .andExpect(status().isOk).andExpect(content().string(not(containsString("Secret case"))))
        }
    }

    @Test
    fun `changes require a CSRF token`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Case", public = false)

        mvc.perform(
            postRequest("/ClassificationController/createClassification").session(owner.session)
                .param("rcaCaseId", rcaCase.id.toString()).param("type", "1").param("name", "Forged")
                .param("abbreviation", "").param("explanation", ""),
        ).andExpect(status().isForbidden)
        owner.get("/ClassificationController/createClassification?rcaCaseId=${rcaCase.id}&type=1&name=Forged&abbreviation=&explanation=")
            .andExpect(status().isMethodNotAllowed)
    }

    @Test
    fun `accounts of the Play application can log in and get a stronger hash`() {
        userDb.update(
            "INSERT INTO \"user\" (email, name, password) VALUES (?, ?, ?)",
            "old@example.com", "Old user", "5baa61e4c9b93f3f0682250b6cf8331b7ee68fd8",
        )

        Browser().post("/login", "username" to "old@example.com", "password" to "wrong").andExpect(redirectedUrl("/?error"))
        Browser().post("/login", "username" to "old@example.com", "password" to "password").andExpect(redirectedUrl("/user"))

        assertTrue(users.findByEmail("old@example.com").get().password.startsWith("{pbkdf2}"))
        Browser().post("/login", "username" to "old@example.com", "password" to "password").andExpect(redirectedUrl("/user"))
    }

    @Test
    fun `an invited person registers with the mailed link and gets the case until it is unshared`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Shared case", public = false)
        val url = "/rcacases/${rcaCase.id}"

        owner.post("$url/invite", "invitedEmail" to "nonsense").andExpect(jsonPath("$.error").value("invalidEmail"))
        owner.post("$url/invite", "invitedEmail" to "new@example.com")
            .andExpect(jsonPath("$.participant.email").value("new@example.com"))
            .andExpect(jsonPath("$.participant.invited").value(true))
        owner.get("$url/users").andExpect(jsonPath("$.length()").value(2))

        val invitation = invitations.findByEmail("new@example.com").get()
        val link = mailer.invitationLink(invitation, cases.findById(rcaCase.id)!!).removePrefix("http://localhost:8080")
        val invited = Browser()
        invited.get(link).andExpect(status().isOk).andExpect(content().string(containsString("new@example.com")))
        invited.post(
            "/register",
            "name" to "New", "email" to "new@example.com", "password" to "secret", "passwordConfirmation" to "secret",
            "invitationId" to invitation.id.toString(), "rcaCaseId" to rcaCase.id.toString(),
            "inviteHash" to link.substringAfterLast('/').replace("%3D", "="),
        ).andExpect(redirectedUrl("/${rcaCase.hash}"))
        invited.get("/${rcaCase.hash}").andExpect(status().isOk)

        owner.post("$url/users/remove", "email" to "owner@example.com").andExpect(jsonPath("$.success").value(false))
        owner.post("$url/users/remove", "email" to "new@example.com").andExpect(jsonPath("$.success").value(true))
        invited.get("/${rcaCase.hash}").andExpect(status().isForbidden)
    }

    @Test
    fun `an invitation can be extended to another case and withdrawn`() {
        val owner = register("owner@example.com")
        val (first, second) = listOf("First", "Second").map { owner.createCase(it, public = false) }
        listOf(first, second).forEach {
            owner.post("/rcacases/${it.id}/invite", "invitedEmail" to "new@example.com").andExpect(status().isOk)
        }

        owner.post("/rcacases/${first.id}/users/remove", "email" to "new@example.com", "invited" to "true")
            .andExpect(jsonPath("$.success").value(true))

        assertTrue(invitations.findByCaseId(first.id).isEmpty())
        assertEquals(1, invitations.findByCaseId(second.id).size)
    }

    @Test
    fun `an invited address can be registered only with the invitation link`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Shared case", public = false)
        val registration = arrayOf(
            "name" to "New", "email" to "New@example.com", "password" to "secret", "passwordConfirmation" to "secret",
        )
        owner.post("/rcacases/${rcaCase.id}/invite", "invitedEmail" to "new@example.com").andExpect(status().isOk)

        Browser().post("/register", *registration)
            .andExpect(status().isOk).andExpect(content().string(containsString("link in the invitation email")))
        assertTrue(users.findByEmail("new@example.com").isEmpty)

        owner.post("/rcacases/${rcaCase.id}/users/remove", "email" to "new@example.com", "invited" to "true")
            .andExpect(jsonPath("$.success").value(true))
        Browser().post("/register", *registration).andExpect(redirectedUrl("/user"))
    }

    @Test
    fun `the case of letters in an email address does not matter`() {
        userDb.update(
            "INSERT INTO \"user\" (email, name, password) VALUES (?, ?, ?)",
            "Anna@Example.com", "Anna", "5baa61e4c9b93f3f0682250b6cf8331b7ee68fd8",
        )
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Shared case", public = false)

        owner.post("/rcacases/${rcaCase.id}/invite", "invitedEmail" to "ANNA@example.com")
            .andExpect(jsonPath("$.participant.invited").value(false))
        Browser().post(
            "/register", "name" to "Anna", "email" to "anna@example.com", "password" to "x", "passwordConfirmation" to "x",
        ).andExpect(content().string(containsString("already exists")))

        val anna = Browser()
        anna.post("/login", "username" to "anna@example.com", "password" to "password").andExpect(redirectedUrl("/user"))
        anna.get("/${rcaCase.hash}").andExpect(status().isOk)
    }

    @Test
    fun `too long classification texts are refused with a message`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Case", public = false)
        fun create(explanation: String) = owner.post(
            "/ClassificationController/createClassification",
            "rcaCaseId" to rcaCase.id.toString(), "type" to "1", "name" to "Tools", "abbreviation" to "T",
            "explanation" to explanation,
        )

        create("x".repeat(256)).andExpect(status().isOk).andExpect(jsonPath("$.error").exists())
        create("x".repeat(255)).andExpect(jsonPath("$.success").value(true))
    }

    @Test
    fun `classifications are imported only from cases the user can view`() {
        val owner = register("owner@example.com")
        val source = owner.createCase("Source", public = false)
        owner.post(
            "/ClassificationController/createClassification",
            "rcaCaseId" to source.id.toString(), "type" to "2", "name" to "Testing", "abbreviation" to "T", "explanation" to "",
        ).andExpect(jsonPath("$.success").value(true))

        val copy = owner.createCase("Copy", public = false, importId = source.id)
        val stolen = register("other@example.com").createCase("Stolen", public = false, importId = source.id)

        assertEquals(listOf("Testing"), cases.getClassificationsByCaseId(copy.id).map { it.name })
        assertTrue(cases.getClassificationsByCaseId(stolen.id).isEmpty())
    }

    @Test
    fun `every page renders in both languages and escapes user text`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("</script><script>alert(1)</script>", public = true)
        val pages = listOf(
            "/", "/register", "/password/forgot", "/password/forgot?sent", "/password/reset/unknown", "/password/change", "/about", "/contact", "/help", "/monitoring", "/user", "/rcacases/new",
            "/rcacases/${rcaCase.id}/edit", "/${rcaCase.hash}", "/${rcaCase.hash}/table", "/${rcaCase.hash}/dimensions",
            "/monitoring/case-selecting?showCases=myCases",
            "/monitoring/causes-and-corrections?whatToShow=causes,corrections&allCases=true",
        )

        listOf("en", "fi").forEach { language ->
            owner.get("/about?language=$language")
            pages.forEach { page ->
                val result = owner.get(page).andReturn().response
                assertTrue(result.status == 200 || page == "/", "$page returned ${result.status}")
                assertFalse(result.contentAsString.contains("</script><script>alert(1)"), "$page does not escape the case name")
                assertFalse(result.contentAsString.contains("??"), "$page has a missing message in $language")
            }
        }
    }

    @Test
    fun `a reset link changes the password once and a newer link replaces it`() {
        register("user@example.com")
        val (old, new) = List(2) { resetPath("user@example.com")!! }
        val browser = Browser()

        browser.reset(old, "stolen").andExpect(status().isOk)
        browser.get(new).andExpect(status().isOk).andExpect(header().string("Referrer-Policy", "no-referrer"))
            .andExpect(content().string(containsString("newPassword")))
        browser.post(new, "newPassword" to "changed", "passwordConfirmation" to "different").andExpect(status().isOk)
        browser.reset(new, "changed").andExpect(redirectedUrl("/?passwordChanged"))
        browser.reset(new, "again").andExpect(status().isOk)

        listOf("secret", "stolen", "again").forEach { assertFalse(canLogIn("user@example.com", it), it) }
        assertTrue(canLogIn("user@example.com", "changed"))
    }

    @Test
    fun `reset links expire and are limited for each user`() {
        register("user@example.com")
        register("other@example.com")
        val links = List(4) { resetPath("user@example.com") }
        assertEquals(listOf(true, true, true, false), links.map { it != null })
        assertTrue(resetPath("other@example.com") != null)

        userDb.update("UPDATE passwordreset SET expires = CURRENT_TIMESTAMP - INTERVAL '1' SECOND")
        Browser().reset(links[2]!!, "late").andExpect(status().isOk)
        assertTrue(canLogIn("user@example.com", "secret"))
    }

    @Test
    fun `simultaneous requests do not get past the limit of reset links`() {
        register("user@example.com")
        val user = users.findByEmail("user@example.com").get()

        val links = java.util.concurrent.Executors.newFixedThreadPool(8).use { pool ->
            List(16) { pool.submit<String?> { passwords.createResetLink(user) } }.map { it.get() }
        }

        assertEquals(3, links.count { it != null })
    }

    @Test
    fun `asking for a reset link does not tell whether the address has an account`() {
        register("user@example.com")

        listOf("user@example.com", "nobody@example.com", "").forEach { email ->
            Browser().post("/password/forgot", "email" to email).andExpect(redirectedUrl("/password/forgot?sent"))
        }
    }

    @Test
    fun `changing the password requires the current one and cancels a reset link`() {
        val user = register("user@example.com")
        val link = resetPath("user@example.com")!!
        fun change(current: String, new: String) =
            user.post("/password/change", "currentPassword" to current, "newPassword" to new, "passwordConfirmation" to new)

        Browser().get("/password/change").andExpect(status().is3xxRedirection)
        change("wrong", "changed").andExpect(status().isOk)
        change("secret", " ").andExpect(status().isOk)
        assertTrue(canLogIn("user@example.com", "secret"))

        change("secret", "changed").andExpect(redirectedUrl("/password/change?changed"))
        user.get("/user").andExpect(status().isOk)
        Browser().reset(link, "stolen").andExpect(status().isOk)
        assertTrue(canLogIn("user@example.com", "changed"))
    }

    private fun resetPath(email: String): String? =
        passwords.createResetLink(users.findByEmail(email).get())?.let { java.net.URI(it).path }

    private fun Browser.reset(path: String, password: String): ResultActions =
        post(path, "newPassword" to password, "passwordConfirmation" to password)

    private fun canLogIn(email: String, password: String): Boolean =
        Browser().post("/login", "username" to email, "password" to password).andReturn().response.redirectedUrl == "/user"

    private data class CreatedCase(val id: Long, val hash: String)

    private fun register(email: String): Browser = Browser().apply {
        post("/register", "name" to email.substringBefore('@'), "email" to email, "password" to "secret", "passwordConfirmation" to "secret")
            .andExpect(redirectedUrl("/user"))
    }

    private fun Browser.createCase(name: String, public: Boolean, importId: Long? = null): CreatedCase {
        val location = post(
            "/rcacases/new",
            "caseName" to name, "isCasePublic" to public.toString(), "importId" to (importId?.toString() ?: ""),
        ).andExpect(status().is3xxRedirection).andReturn().response.redirectedUrl!!
        val hash = location.removePrefix("/")
        return CreatedCase(cases.findIdByURLHash(hash)!!, hash)
    }

    /** Keeps a session and sends the CSRF token that the pages contain. */
    private inner class Browser {
        var session = MockHttpSession()

        fun get(url: String): ResultActions = mvc.perform(getRequest(java.net.URI(url)).session(session)).also(::keepSession)

        fun post(url: String, vararg parameters: Pair<String, String>): ResultActions {
            val page = get("/about").andReturn().response.contentAsString
            val token = Regex("name=\"csrf-token\" content=\"([^\"]+)\"").find(page)!!.groupValues[1]
            val request = postRequest(url).session(session).header("X-CSRF-TOKEN", token)
            parameters.forEach { (name, value) -> request.param(name, value) }
            return mvc.perform(request).also(::keepSession)
        }

        private fun keepSession(result: ResultActions) {
            (result.andReturn().request.getSession(false) as? MockHttpSession)?.let { session = it }
        }
    }
}
