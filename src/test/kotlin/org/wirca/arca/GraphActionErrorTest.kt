package org.wirca.arca

import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod.DELETE
import org.springframework.http.HttpMethod.PATCH
import org.springframework.http.HttpMethod.POST
import org.springframework.http.HttpMethod.PUT
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** What the actions of the cause graph refuse, and how. */
class GraphActionErrorTest : FullApplicationTest() {
    private val unknownId = "999999"

    @Test
    fun `causes are added only by people with access, to existing causes and with a valid name`() {
        val owner = register("owner@example.com")
        val publicCase = owner.createCase("Open case", public = true)
        val privateCase = owner.createCase("Secret case", public = false)
        fun Browser.addCause(cause: Any, name: String) = api(POST, "/api/causes/$cause/children", """{"name": "$name"}""")

        Browser().addCause(root(publicCase), "Anonymous").andExpect(status().isForbidden)
        register("other@example.com").addCause(root(privateCase), "Intruder").andExpect(status().isForbidden)
        owner.addCause(unknownId, "Lost").andExpect(status().isNotFound)
        owner.addCause(root(privateCase), "   ").andExpect(status().isBadRequest)
        owner.addCause(root(privateCase), "x".repeat(256)).andExpect(status().isBadRequest)
        owner.addCause(root(privateCase), "x".repeat(255)).andExpect(status().isCreated).andExpect(jsonPath("$.id").exists())

        assertEquals(listOf("x".repeat(255)), causeNames(privateCase) - "Secret case")
        assertEquals(listOf("Open case"), causeNames(publicCase))
    }

    @Test
    fun `only the creator and the owner rename or delete a cause, and nobody the root`() {
        val owner = register("owner@example.com")
        val member = register("member@example.com")
        val case = owner.createCase("Shared case", public = false)
        owner.invite(case, "member@example.com")
        val ownersCause = owner.addCause(case, root(case), "By owner")
        val membersCause = member.addCause(case, root(case), "By member")
        fun Browser.rename(cause: Any, name: String) = api(PATCH, "/api/causes/$cause", """{"name": "$name"}""")
        fun Browser.delete(cause: Long) = api(DELETE, "/api/causes/$cause")

        owner.rename(root(case), "New problem").andExpect(status().isForbidden)
        owner.delete(root(case)).andExpect(status().isForbidden)
        member.rename(ownersCause, "Taken over").andExpect(status().isForbidden)
        member.delete(ownersCause).andExpect(status().isForbidden)
        Browser().rename(membersCause, "Anonymous").andExpect(status().isUnauthorized)
        owner.rename(unknownId, "Lost").andExpect(status().isNotFound)
        member.rename(membersCause, "x".repeat(256)).andExpect(status().isBadRequest)
        assertEquals(setOf("Shared case", "By owner", "By member"), causeNames(case).toSet())

        member.rename(membersCause, "Renamed by member").andExpect(status().isNoContent)
        owner.rename(membersCause, "Renamed by owner").andExpect(status().isNoContent)
        owner.delete(membersCause).andExpect(status().isNoContent)
        owner.delete(membersCause).andExpect(status().isNotFound)
        assertEquals(setOf("Shared case", "By owner"), causeNames(case).toSet())
    }

    @Test
    fun `a cause is liked once by each person, except that the owner may like it more`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Open case", public = true)
        val cause = owner.addCause(case, root(case), "Liked")
        val other = register("other@example.com")
        fun Browser.like(add: Boolean = true, of: Any = cause) = api(if (add) PUT else DELETE, "/api/causes/$of/like")

        other.like().andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.hasLiked").value(true))
        other.like().andExpect(status().isForbidden)
        owner.like().andExpect(jsonPath("$.count").value(2))
        owner.like().andExpect(jsonPath("$.count").value(3)).andExpect(jsonPath("$.isOwner").value(true))
        other.like(add = false).andExpect(jsonPath("$.count").value(2))
        other.like(add = false).andExpect(status().isForbidden)
        Browser().like().andExpect(status().isForbidden)
        owner.like(of = unknownId).andExpect(status().isNotFound)

        val privateCase = owner.createCase("Secret case", public = false)
        other.like(of = root(privateCase)).andExpect(status().isForbidden)
    }

    @Test
    fun `relations connect two different causes of the same case`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Case", public = false)
        val otherCase = owner.createCase("Other case", public = false)
        val (first, second) = listOf("First", "Second").map { owner.addCause(case, root(case), it) }
        fun Browser.relate(from: Long, to: Any, delete: Boolean = false) =
            if (delete) api(DELETE, "/api/causes/$from/relations/$to")
            else api(POST, "/api/causes/$from/relations", """{"toId": $to}""")

        owner.relate(first, first).andExpect(status().isBadRequest)
        owner.relate(first, root(otherCase)).andExpect(status().isBadRequest)
        owner.relate(first, unknownId).andExpect(status().isNotFound)
        register("other@example.com").relate(first, second).andExpect(status().isForbidden)
        owner.relate(first, second, delete = true).andExpect(status().isNotFound)
        assertEquals(2, relationCount(case))

        owner.relate(first, second).andExpect(status().isCreated)
        owner.relate(second, first, delete = true).andExpect(status().isNoContent)
        owner.relate(second, first, delete = true).andExpect(status().isNotFound)
        assertEquals(2, relationCount(case))
    }

    @Test
    fun `causes of a private case are moved only by its members`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Secret case", public = false)
        val cause = owner.addCause(case, root(case), "Moved")
        fun Browser.move(cause: String) = api(PUT, "/api/causes/$cause/position", """{"x": 5, "y": 7}""")

        register("other@example.com").move("$cause").andExpect(status().isForbidden)
        Browser().move("$cause").andExpect(status().isForbidden)
        owner.move(unknownId).andExpect(status().isNotFound)
        owner.move("$cause").andExpect(status().isNoContent)

        assertEquals(listOf(5, 7), mainDb.queryForList("SELECT xCoordinate, yCoordinate FROM cause WHERE id = ?", cause).single().values.map { (it as Number).toInt() })
    }

    @Test
    fun `only the owner manages classifications, and only valid ones of the same case`() {
        val owner = register("owner@example.com")
        val member = register("member@example.com")
        val case = owner.createCase("Case", public = true)
        val otherCase = owner.createCase("Other case", public = true)
        owner.invite(case, "member@example.com")
        fun json(name: String, dimension: String) =
            """{"dimension": "$dimension", "name": "$name", "abbreviation": "", "explanation": ""}"""
        fun Browser.create(hash: String, dimension: String = "PROCESS_AREA", name: String = "Testing") =
            api(POST, "/api/cases/$hash/classifications", json(name, dimension))
        fun Browser.edit(hash: String, id: Any, name: String = "Edited", dimension: String = "PROCESS_AREA") =
            api(PUT, "/api/cases/$hash/classifications/$id", json(name, dimension))
        fun Browser.remove(hash: String, id: Any) = api(DELETE, "/api/cases/$hash/classifications/$id")
        fun ResultActions.refused(message: String) =
            andExpect(status().isBadRequest).andExpect(jsonPath("$.detail", containsString(message)))
        fun ResultActions.createdId() =
            andExpect(status().isCreated).andReturn().response.contentAsString.let { Regex("\"id\":(\\d+)").find(it)!!.groupValues[1].toLong() }

        val testing = owner.create(case.hash).createdId()
        val foreign = owner.create(otherCase.hash, name = "Elsewhere").createdId()

        member.create(case.hash).andExpect(status().isForbidden)
        member.edit(case.hash, testing).andExpect(status().isForbidden)
        member.remove(case.hash, testing).andExpect(status().isForbidden)
        Browser().create(case.hash).andExpect(status().isUnauthorized)
        owner.create("unknown").andExpect(status().isNotFound)
        owner.create(case.hash, dimension = "SOMEWHERE").andExpect(status().isBadRequest)
        owner.create(case.hash, name = " ").refused("name is required")
        owner.edit(case.hash, testing, dimension = "1").andExpect(status().isBadRequest)
        owner.edit(case.hash, testing, name = "").refused("name")
        owner.edit(case.hash, unknownId).andExpect(status().isNotFound)
        owner.edit(case.hash, foreign).andExpect(status().isNotFound)
        owner.remove(case.hash, foreign).andExpect(status().isNotFound)
        owner.remove(case.hash, unknownId).andExpect(status().isNotFound)
        assertEquals(listOf("Testing"), cases.getClassificationsByCaseId(case.id).map { it.name })
        assertEquals(listOf("Elsewhere"), cases.getClassificationsByCaseId(otherCase.id).map { it.name })

        owner.edit(case.hash, testing).andExpect(status().isNoContent)
        owner.remove(case.hash, testing).andExpect(status().isNoContent)
        assertEquals(emptyList<String>(), cases.getClassificationsByCaseId(case.id).map { it.name })
    }

    @Test
    fun `anonymous visitors change a public case only when its owner allows it`() {
        val owner = register("owner@example.com")
        val member = register("member@example.com")
        val case = owner.createCase("Workshop", public = true)
        owner.invite(case, "member@example.com")
        val cause = owner.addCause(case, root(case), "Existing")
        val other = owner.addCause(case, root(case), "Other")
        val visitor = Browser()
        fun changes(): List<ResultActions> = listOf(
            visitor.api(POST, "/api/causes/${root(case)}/children", """{"name": "Anonymous idea"}"""),
            visitor.api(PUT, "/api/causes/$cause/position", """{"x": 1, "y": 2}"""),
            visitor.api(POST, "/api/causes/$cause/relations", """{"toId": $other}"""),
            visitor.api(DELETE, "/api/causes/$cause/relations/${root(case)}"),
            visitor.api(POST, "/api/causes/$cause/corrections", """{"name": "Fix", "description": "Soon"}"""),
            visitor.api(PUT, "/api/causes/$cause/classifications", """{"classifications": []}"""),
        )
        fun Browser.allowAnonymous(allow: Boolean) = post(
            "/cases/${case.hash}",
            "caseName" to "Workshop", "isCasePublic" to "true", "anonymousEditing" to "$allow",
        )

        changes().forEach { it.andExpect(status().isForbidden) }
        member.allowAnonymous(true).andExpect(status().is3xxRedirection)
        changes().forEach { it.andExpect(status().isForbidden) }

        owner.allowAnonymous(true).andExpect(status().is3xxRedirection)
        changes().forEach { it.andExpect(status().is2xxSuccessful) }
        assertEquals(null, mainDb.queryForObject("SELECT creatorId FROM cause WHERE name = 'Anonymous idea'", Long::class.java))
        visitor.api(PUT, "/api/causes/$cause/like").andExpect(status().isForbidden)
        visitor.api(PATCH, "/api/causes/$cause", """{"name": "Renamed"}""").andExpect(status().isUnauthorized)
        visitor.api(DELETE, "/api/causes/$cause").andExpect(status().isForbidden)

        owner.post(
            "/cases/${case.hash}",
            "caseName" to "Workshop", "isCasePublic" to "false", "anonymousEditing" to "true",
        ).andExpect(status().is3xxRedirection)
        visitor.api(POST, "/api/causes/${root(case)}/children", """{"name": "Too late"}""").andExpect(status().isForbidden)
    }

    private fun Browser.invite(case: CreatedCase, email: String) {
        api(POST, "/api/cases/${case.hash}/invitations", """{"email": "$email"}""").andExpect(status().isCreated)
    }

    private fun root(case: CreatedCase): Long =
        mainDb.queryForObject("SELECT problemId FROM rcacase WHERE id = ?", Long::class.java, case.id)!!

    private fun causeNames(case: CreatedCase): List<String> =
        mainDb.queryForList("SELECT name FROM cause WHERE rcaCaseId = ? ORDER BY id", String::class.java, case.id).filterNotNull()

    private fun relationCount(case: CreatedCase): Int = mainDb.queryForObject(
        "SELECT COUNT(*) FROM relation r JOIN cause c ON c.id = r.causeFrom WHERE c.rcaCaseId = ?", Int::class.java, case.id,
    )!!

    private fun Browser.addCause(case: CreatedCase, parent: Long, name: String): Long {
        api(POST, "/api/causes/$parent/children", """{"name": "$name"}""").andExpect(status().isCreated)
        return mainDb.queryForObject(
            "SELECT MAX(id) FROM cause WHERE rcaCaseId = ? AND name = ?", Long::class.java, case.id, name,
        )!!
    }
}
