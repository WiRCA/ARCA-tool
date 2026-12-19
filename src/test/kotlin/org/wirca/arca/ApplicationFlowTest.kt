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
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.json.JsonCompareMode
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
import org.wirca.arca.rcacase.RcaCaseCreationService
import org.wirca.arca.rcacase.RcaCaseForm

/** Account, access and page flows through the whole application. */
class ApplicationFlowTest : FullApplicationTest() {
    @Autowired private lateinit var caseCreation: RcaCaseCreationService

    @Test
    fun `anonymous visitors cannot list, open or edit cases through the management pages`() {
        val owner = register("owner@example.com")
        val privateCase = owner.createCase("Secret case", public = false)
        val publicCase = owner.createCase("Open case", public = true)
        val visitor = Browser()

        visitor.get("/cases").andExpect(status().is3xxRedirection)
        visitor.get("/cases/new").andExpect(status().is3xxRedirection)
        visitor.get("/cases/${publicCase.hash}/edit").andExpect(status().is3xxRedirection)
        visitor.post("/cases/${publicCase.hash}", "caseName" to "Defaced").andExpect(status().is3xxRedirection)
        visitor.get("/cases/${privateCase.hash}").andExpect(redirectedUrl("/"))
        visitor.get("/cases/${privateCase.hash}/table").andExpect(redirectedUrl("/"))
        visitor.get("/api/cases/${privateCase.hash}/events?after=0").andExpect(status().isUnauthorized)
        visitor.api(HttpMethod.GET, "/api/cases/${publicCase.hash}/participants").andExpect(status().isUnauthorized)
        visitor.get("/cases/${publicCase.hash}").andExpect(status().isOk)

        assertEquals("Open case", cases.findById(publicCase.id)!!.caseName)
    }

    @Test
    fun `viewing a public case does not give other users rights to manage it`() {
        val publicCase = register("owner@example.com").createCase("Open case", public = true)
        val other = register("other@example.com")

        other.get("/cases/${publicCase.hash}/edit").andExpect(status().isForbidden)
        other.post("/cases/${publicCase.hash}", "caseName" to "Defaced").andExpect(status().isForbidden)
        other.api(HttpMethod.GET, "/api/cases/${publicCase.hash}/participants").andExpect(status().isForbidden)
        other.api(HttpMethod.POST, "/api/cases/${publicCase.hash}/invitations", """{"email": "x@example.com"}""")
            .andExpect(status().isForbidden)
        other.api(HttpMethod.POST, "/api/cases/${publicCase.hash}/classifications", classification("Forged"))
            .andExpect(status().isForbidden)
    }

    @Test
    fun `live updates of a private case tell a lost session apart from missing rights`() {
        val owner = register("owner@example.com")
        val privateCase = owner.createCase("Secret case", public = false)
        val updates = "/api/cases/${privateCase.hash}/events?after=0"

        register("other@example.com").get(updates).andExpect(status().isForbidden)

        owner.session = MockHttpSession()
        owner.get(updates).andExpect(status().isUnauthorized)
        owner.get("/cases/${privateCase.hash}").andExpect(redirectedUrl("/"))
        owner.post("/login", "username" to "owner@example.com", "password" to "secret")
            .andExpect(redirectedUrl("/cases/${privateCase.hash}"))
    }

    @Test
    fun `monitoring hides cases that the visitor may not view`() {
        val privateCase = register("owner@example.com").createCase("Secret case", public = false)
        listOf(Browser(), register("other@example.com")).forEach { browser ->
            listOf(
                "/api/monitoring/causes?cases=${privateCase.id}",
                "/api/monitoring/corrections?cases=${privateCase.id}",
                "/monitoring/causes-and-corrections/export.csv?whatToShow=causes&selectedCases=${privateCase.id}",
            ).forEach { url ->
                browser.get(url).andExpect(status().isOk).andExpect(content().string(not(containsString("Secret case"))))
            }
        }
    }

    @Test
    fun `the owner monitors causes and corrective actions by status`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Late release", public = false)
        val cause = mainDb.queryForObject("SELECT problemId FROM rcacase WHERE id = ?", Long::class.java, rcaCase.id)
        owner.api(HttpMethod.POST, "/api/causes/$cause/corrections", """{"name": "Automate", "description": "All tests"}""")
        owner.api(HttpMethod.PUT, "/api/causes/$cause/like")
        owner.api(HttpMethod.PUT, "/api/causes/$cause/status", """{"status": "FIXED"}""").andExpect(status().is2xxSuccessful)

        val causes = "/api/monitoring/causes?cases=${rcaCase.id}"
        owner.get("$causes&statuses=FIXED,ELIMINATION").andExpect(content().json(
            """[{"id": $cause, "name": "Late release", "caseName": "Late release", "status": "FIXED", "likeCount": 1,
                "hasLiked": true, "isOwner": true, "correctionCount": 1}]""",
        ))
        owner.get("$causes&statuses=DETECTED").andExpect(content().json("[]", JsonCompareMode.STRICT))
        owner.get("$causes&statuses=UNKNOWN").andExpect(status().isBadRequest)
        owner.get("/api/monitoring/corrections?cases=${rcaCase.id}").andExpect(content().json(
            """[{"causeId": $cause, "name": "Automate", "description": "All tests", "status": "IDEA", "likeCount": 0, "isOwner": true}]""",
        ))
        owner.get("/monitoring/causes-and-corrections/export.csv?whatToShow=causes,corrections&selectedCases=${rcaCase.id}&selectedCauseStatuses=FIXED&selectedCorrectionStatuses=")
            .andExpect(content().string(containsString("Automate")))
    }

    @Test
    fun `changes require a CSRF token`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Case", public = false)

        val url = "/api/cases/${rcaCase.hash}/classifications"

        mvc.perform(
            postRequest(url).session(owner.session).contentType(MediaType.APPLICATION_JSON).content(classification("Forged")),
        ).andExpect(status().isForbidden)
        owner.get(url).andExpect(status().isMethodNotAllowed)
        assertTrue(cases.getClassificationsByCaseId(rcaCase.id).isEmpty())
    }

    @Test
    fun `accounts of the Play application can log in and get a stronger hash`() {
        userDb.update(
            "INSERT INTO \"user\" (email, name, password) VALUES (?, ?, ?)",
            "old@example.com", "Old user", "5baa61e4c9b93f3f0682250b6cf8331b7ee68fd8",
        )

        Browser().post("/login", "username" to "old@example.com", "password" to "wrong").andExpect(redirectedUrl("/?error"))
        Browser().post("/login", "username" to "old@example.com", "password" to "password").andExpect(redirectedUrl("/cases"))

        assertTrue(users.findByEmail("old@example.com").get().password.startsWith("{pbkdf2}"))
        Browser().post("/login", "username" to "old@example.com", "password" to "password").andExpect(redirectedUrl("/cases"))
    }

    @Test
    fun `an invited person registers with the mailed link and gets the case until it is unshared`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Shared case", public = false)
        val url = "/api/cases/${rcaCase.hash}"

        owner.invite(rcaCase, "nonsense").andExpect(status().isBadRequest).andExpect(jsonPath("$.detail").exists())
        owner.invite(rcaCase, "new@example.com")
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.email").value("new@example.com"))
            .andExpect(jsonPath("$.invited").value(true))
        owner.api(HttpMethod.GET, "$url/participants").andExpect(jsonPath("$.length()").value(2))

        val invitation = invitations.findByEmail("new@example.com").get()
        val link = mailer.invitationLink(invitation, cases.findById(rcaCase.id)!!).removePrefix("http://localhost:8080")
        val invited = Browser()
        invited.get(link).andExpect(status().isOk).andExpect(content().string(containsString("new@example.com")))
        invited.post(
            "/register",
            "name" to "New", "email" to "new@example.com", "password" to "secret", "passwordConfirmation" to "secret",
            "invitationId" to invitation.id.toString(), "rcaCaseId" to rcaCase.id.toString(),
            "inviteHash" to link.substringAfterLast('/').replace("%3D", "="),
        ).andExpect(redirectedUrl("/cases/${rcaCase.hash}"))
        invited.get("/cases/${rcaCase.hash}").andExpect(status().isOk)

        owner.api(HttpMethod.DELETE, "$url/members/${userId("owner@example.com")}").andExpect(status().isForbidden)
        owner.api(HttpMethod.DELETE, "$url/members/${userId("new@example.com")}").andExpect(status().isNoContent)
        owner.api(HttpMethod.DELETE, "$url/members/${userId("new@example.com")}").andExpect(status().isNotFound)
        invited.get("/cases/${rcaCase.hash}").andExpect(status().isForbidden)
    }

    @Test
    fun `creating a case does not undo sharing changes made meanwhile`() {
        val owner = register("owner@example.com")
        val (removed, added) = listOf("Removed", "Added").map { owner.createCase(it, public = false) }
        register("member@example.com")
        owner.invite(removed, "member@example.com").andExpect(status().isCreated)
        val asLoaded = users.findByEmail("member@example.com").get()

        owner.api(HttpMethod.DELETE, "/api/cases/${removed.hash}/members/${asLoaded.id}").andExpect(status().isNoContent)
        owner.invite(added, "member@example.com").andExpect(status().isCreated)
        val created = caseCreation.create(RcaCaseForm(caseName = "New case"), asLoaded)

        val caseIds = users.findByEmail("member@example.com").get().caseIds
        assertTrue(caseIds.containsAll(listOf(added.id, created.id)))
        assertFalse(removed.id in caseIds)
    }

    @Test
    fun `an invitation can be extended to another case and withdrawn`() {
        val owner = register("owner@example.com")
        val (first, second) = listOf("First", "Second").map { owner.createCase(it, public = false) }
        listOf(first, second).forEach { owner.invite(it, "new@example.com").andExpect(status().isCreated) }

        owner.api(HttpMethod.DELETE, "/api/cases/${first.hash}/invitations/${invitationId("new@example.com")}")
            .andExpect(status().isNoContent)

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
        owner.invite(rcaCase, "new@example.com").andExpect(status().isCreated)

        Browser().post("/register", *registration)
            .andExpect(status().isOk).andExpect(content().string(containsString("link in the invitation email")))
        assertTrue(users.findByEmail("new@example.com").isEmpty)

        owner.api(HttpMethod.DELETE, "/api/cases/${rcaCase.hash}/invitations/${invitationId("new@example.com")}")
            .andExpect(status().isNoContent)
        Browser().post("/register", *registration).andExpect(redirectedUrl("/cases"))
    }

    @Test
    fun `the case of letters in an email address does not matter`() {
        userDb.update(
            "INSERT INTO \"user\" (email, name, password) VALUES (?, ?, ?)",
            "Anna@Example.com", "Anna", "5baa61e4c9b93f3f0682250b6cf8331b7ee68fd8",
        )
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Shared case", public = false)

        owner.invite(rcaCase, "ANNA@example.com").andExpect(jsonPath("$.invited").value(false))
        Browser().post(
            "/register", "name" to "Anna", "email" to "anna@example.com", "password" to "x", "passwordConfirmation" to "x",
        ).andExpect(content().string(containsString("already exists")))

        val anna = Browser()
        anna.post("/login", "username" to "anna@example.com", "password" to "password").andExpect(redirectedUrl("/cases"))
        anna.get("/cases/${rcaCase.hash}").andExpect(status().isOk)
    }

    @Test
    fun `too long registration fields are refused with a message`() {
        fun register(name: String, email: String) = Browser().post(
            "/register", "name" to name, "email" to email, "password" to "x", "passwordConfirmation" to "x",
        )

        register("x".repeat(65), "long@example.com")
            .andExpect(status().isOk).andExpect(content().string(containsString("at most 64 characters")))
        register("Long", "x".repeat(244) + "@example.com")
            .andExpect(status().isOk).andExpect(content().string(containsString("at most 255 characters")))
        register("", "x".repeat(70) + "@example.com").andExpect(redirectedUrl("/cases"))

        assertEquals("x".repeat(64), users.findByEmail("x".repeat(70) + "@example.com").get().name)
    }

    @Test
    fun `too long classification texts are refused with a message`() {
        val owner = register("owner@example.com")
        val rcaCase = owner.createCase("Case", public = false)
        fun create(explanation: String) = owner.api(
            HttpMethod.POST, "/api/cases/${rcaCase.hash}/classifications", classification("Tools", explanation = explanation),
        )

        create("x".repeat(256)).andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.detail").value(containsString("explanation")))
        create("x".repeat(255)).andExpect(status().isCreated).andExpect(jsonPath("$.id").exists())
    }

    @Test
    fun `classifications are imported only from cases the user can view`() {
        val owner = register("owner@example.com")
        val source = owner.createCase("Source", public = false)
        owner.api(
            HttpMethod.POST, "/api/cases/${source.hash}/classifications",
            classification("Testing", dimension = "PROCESS_AREA"),
        ).andExpect(status().isCreated)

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
            "/", "/register", "/password/forgot", "/password/forgot?sent", "/password/reset/unknown", "/password/change", "/about", "/contact", "/help", "/monitoring", "/cases", "/cases/new",
            "/cases/${rcaCase.hash}/edit", "/cases/${rcaCase.hash}", "/cases/${rcaCase.hash}/table",
            "/cases/${rcaCase.hash}/dimensions",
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
        user.get("/cases").andExpect(status().isOk)
        Browser().reset(link, "stolen").andExpect(status().isOk)
        assertTrue(canLogIn("user@example.com", "changed"))
    }

    private fun resetPath(email: String): String? =
        passwords.createResetLink(users.findByEmail(email).get())?.let { java.net.URI(it).path }

    private fun Browser.reset(path: String, password: String): ResultActions =
        post(path, "newPassword" to password, "passwordConfirmation" to password)

    private fun canLogIn(email: String, password: String): Boolean =
        Browser().post("/login", "username" to email, "password" to password).andReturn().response.redirectedUrl == "/cases"

    private fun Browser.invite(rcaCase: CreatedCase, email: String) =
        api(HttpMethod.POST, "/api/cases/${rcaCase.hash}/invitations", """{"email": "$email"}""")

    private fun userId(email: String) = users.findByEmail(email).get().id

    private fun invitationId(email: String) = invitations.findByEmail(email).get().id

    private fun classification(name: String, dimension: String = "CAUSE_CLASS", explanation: String = "") =
        """{"dimension": "$dimension", "name": "$name", "abbreviation": "T", "explanation": "$explanation"}"""
}
