package org.wirca.arca.casepage

import org.hamcrest.Matchers.containsString
import org.hamcrest.Matchers.not
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.header
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.wirca.arca.FullApplicationTest

/** What the server gives to the cause graph in React. */
class CauseGraphPageTest : FullApplicationTest() {
    @Test
    fun `the page and its built files open without logging in and the files may be cached`() {
        val case = register("owner@example.com").createCase("Late </script> release", public = true)
        val visitor = Browser()

        val page = visitor.get("/cases/${case.hash}?view=new")
            .andExpect(status().isOk)
            .andExpect(content().string(containsString("id=\"case-graph\"")))
            .andExpect(content().string(not(containsString("Late </script> release"))))
            .andReturn().response.contentAsString

        val files = Regex("\"(/app/assets/[^\"]+)\"").findAll(page).map { it.groupValues[1] }.toList()
        assert(files.any { it.endsWith(".js") } && files.any { it.endsWith(".css") }) { "Script and styles in $files" }
        files.forEach { file ->
            visitor.get(file).andExpect(status().isOk).andExpect(header().string("Cache-Control", containsString("immutable")))
        }
    }

    @Test
    fun `corrective actions are listed for those who may see the case`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Private case", public = false)
        val cause = mainDb.queryForObject("SELECT problemId FROM rcacase WHERE id = ?", Long::class.java, case.id)
        val corrections = "/api/causes/$cause/corrections"
        owner.api(HttpMethod.POST, corrections, """{"name": "Automate", "description": "All <b>tests</b>"}""")
            .andExpect(status().isCreated)
        val id = mainDb.queryForObject("SELECT id FROM correction WHERE causeId = ?", Long::class.java, cause)
        owner.api(HttpMethod.PUT, "/api/corrections/$id/like").andExpect(status().isOk)

        owner.api(HttpMethod.GET, corrections).andExpect(status().isOk)
            .andExpect(content().json("""[{"id": $id, "name": "Automate", "description": "All <b>tests</b>", "likeCount": 1, "hasLiked": true}]"""))
        register("stranger@example.com").api(HttpMethod.GET, corrections).andExpect(status().isForbidden)
        Browser().api(HttpMethod.GET, corrections).andExpect(status().is4xxClientError)

        mainDb.update("UPDATE rcacase SET isCasePublic = TRUE WHERE id = ?", case.id)
        Browser().api(HttpMethod.GET, corrections).andExpect(status().isOk)
            .andExpect(jsonPath("$[0].hasLiked").value(false))
        Browser().api(HttpMethod.GET, "/api/causes/999999/corrections").andExpect(status().isNotFound)
    }
}
