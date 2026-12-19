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
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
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
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.user.InvitationMailer
import org.wirca.arca.user.InvitationRepository
import org.wirca.arca.user.PasswordService
import org.wirca.arca.user.UserRepository


/**
 * Runs the whole application, including the security filters, the templates and the database migrations, on H2.
 * Every test starts with empty databases.
 */
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(
    properties = [
        "spring.datasource.maindb.url=jdbc:h2:mem:flow-main;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.userdb.url=jdbc:h2:mem:flow-user;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1",
    ],
)
abstract class FullApplicationTest {
    @Autowired private lateinit var context: WebApplicationContext
    @Autowired @Qualifier("springSecurityFilterChain") private lateinit var securityFilter: Filter
    @Autowired @Qualifier("mainDbFlyway") private lateinit var mainDbFlyway: Flyway
    @Autowired @Qualifier("userDbFlyway") private lateinit var userDbFlyway: Flyway
    @Autowired @Qualifier("mainDbJdbcTemplate") protected lateinit var mainDb: JdbcTemplate
    @Autowired @Qualifier("userDbJdbcTemplate") protected lateinit var userDb: JdbcTemplate
    @Autowired protected lateinit var users: UserRepository
    @Autowired protected lateinit var invitations: InvitationRepository
    @Autowired protected lateinit var cases: RcaCaseRepository
    @Autowired protected lateinit var mailer: InvitationMailer
    @Autowired protected lateinit var passwords: PasswordService

    protected lateinit var mvc: MockMvc

    @BeforeEach
    fun startWithEmptyDatabases() {
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters<DefaultMockMvcBuilder>(securityFilter).build()
        listOf(mainDb to mainDbFlyway, userDb to userDbFlyway).forEach { (db, flyway) ->
            db.execute("DROP ALL OBJECTS")
            flyway.migrate()
        }
    }

    protected data class CreatedCase(val id: Long, val hash: String)

    protected fun register(email: String): Browser = Browser().apply {
        post("/register", "name" to email.substringBefore('@'), "email" to email, "password" to "secret", "passwordConfirmation" to "secret")
            .andExpect(redirectedUrl("/cases"))
    }

    protected fun Browser.createCase(name: String, public: Boolean, importId: Long? = null): CreatedCase {
        val location = post(
            "/cases",
            "caseName" to name, "isCasePublic" to public.toString(), "importId" to (importId?.toString() ?: ""),
        ).andExpect(status().is3xxRedirection).andReturn().response.redirectedUrl!!
        val hash = location.removePrefix("/cases/")
        return CreatedCase(cases.findIdByURLHash(hash)!!, hash)
    }

    /** Keeps a session and sends the CSRF token that the pages contain. */
    protected inner class Browser {
        var session = MockHttpSession()

        fun get(url: String): ResultActions = mvc.perform(getRequest(java.net.URI(url)).session(session)).also(::keepSession)

        fun post(url: String, vararg parameters: Pair<String, String>): ResultActions {
            val request = postRequest(url).session(session).header("X-CSRF-TOKEN", csrfToken())
            parameters.forEach { (name, value) -> request.param(name, value) }
            return mvc.perform(request).also(::keepSession)
        }

        /** A request to the JSON API, with [json] as the body if given. */
        fun api(method: HttpMethod, url: String, json: String? = null): ResultActions {
            val request = MockMvcRequestBuilders.request(method, url).session(session).header("X-CSRF-TOKEN", csrfToken())
            if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json)
            return mvc.perform(request).also(::keepSession)
        }

        private fun csrfToken(): String {
            val page = get("/about").andReturn().response.contentAsString
            return Regex("name=\"csrf-token\" content=\"([^\"]+)\"").find(page)!!.groupValues[1]
        }

        private fun keepSession(result: ResultActions) {
            (result.andReturn().request.getSession(false) as? MockHttpSession)?.let { session = it }
        }
    }
}
