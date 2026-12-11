package org.wirca.arca

import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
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
        fun Browser.addCause(cause: Long, name: String) =
            post("/CauseController/addCause", "causeId" to "$cause", "name" to name)

        Browser().addCause(root(publicCase), "Anonymous").andExpect(status().isForbidden)
        register("other@example.com").addCause(root(privateCase), "Intruder").andExpect(status().isForbidden)
        owner.post("/CauseController/addCause", "causeId" to unknownId, "name" to "Lost").andExpect(status().isNotFound)
        owner.addCause(root(privateCase), "   ").andExpect(status().isBadRequest)
        owner.addCause(root(privateCase), "x".repeat(256)).andExpect(status().isBadRequest)
        owner.addCause(root(privateCase), "x".repeat(255)).andExpect(status().isOk)

        assertEquals(listOf("x".repeat(255)), causeNames(privateCase) - "Secret case")
        assertEquals(listOf("Open case"), causeNames(publicCase))
    }

    @Test
    fun `only the creator and the owner rename or delete a cause, and nobody the root`() {
        val owner = register("owner@example.com")
        val member = register("member@example.com")
        val case = owner.createCase("Shared case", public = false)
        owner.post("/rcacases/${case.id}/invite", "invitedEmail" to "member@example.com").andExpect(status().isOk)
        val ownersCause = owner.addCause(case, root(case), "By owner")
        val membersCause = member.addCause(case, root(case), "By member")
        fun Browser.rename(cause: Long, name: String) =
            post("/CauseController/renameCause", "causeId" to "$cause", "name" to name)
        fun Browser.delete(cause: Long) = post("/CauseController/deleteCause", "causeId" to "$cause")

        owner.rename(root(case), "New problem").andExpect(status().isForbidden)
        owner.delete(root(case)).andExpect(status().isForbidden)
        member.rename(ownersCause, "Taken over").andExpect(status().isForbidden)
        member.delete(ownersCause).andExpect(status().isForbidden)
        Browser().rename(membersCause, "Anonymous").andExpect(status().isUnauthorized)
        owner.post("/CauseController/renameCause", "causeId" to unknownId, "name" to "Lost").andExpect(status().isNotFound)
        member.rename(membersCause, "x".repeat(256)).andExpect(status().isBadRequest)
        assertEquals(setOf("Shared case", "By owner", "By member"), causeNames(case).toSet())

        member.rename(membersCause, "Renamed by member").andExpect(status().isOk)
        owner.rename(membersCause, "Renamed by owner").andExpect(status().isOk)
        owner.delete(membersCause).andExpect(status().isOk)
        owner.delete(membersCause).andExpect(status().isNotFound)
        assertEquals(setOf("Shared case", "By owner"), causeNames(case).toSet())
    }

    @Test
    fun `a cause is liked once by each person, except that the owner may like it more`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Open case", public = true)
        val cause = owner.addCause(case, root(case), "Liked")
        val other = register("other@example.com")
        fun Browser.like(add: Boolean = true) =
            post(if (add) "/CauseController/like" else "/CauseController/dislike", "causeId" to "$cause")

        other.like().andExpect(jsonPath("$.count").value(1)).andExpect(jsonPath("$.hasliked").value(true))
        other.like().andExpect(status().isForbidden)
        owner.like().andExpect(jsonPath("$.count").value(2))
        owner.like().andExpect(jsonPath("$.count").value(3)).andExpect(jsonPath("$.isowner").value(true))
        other.like(add = false).andExpect(jsonPath("$.count").value(2))
        other.like(add = false).andExpect(status().isForbidden)
        Browser().like().andExpect(status().isForbidden)
        owner.post("/CauseController/like", "causeId" to unknownId).andExpect(status().isNotFound)

        val privateCase = owner.createCase("Secret case", public = false)
        other.post("/CauseController/like", "causeId" to "${root(privateCase)}").andExpect(status().isForbidden)
    }

    @Test
    fun `relations connect two different causes of the same case`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Case", public = false)
        val otherCase = owner.createCase("Other case", public = false)
        val (first, second) = listOf("First", "Second").map { owner.addCause(case, root(case), it) }
        fun Browser.relate(from: Long, to: Long, delete: Boolean = false) = post(
            if (delete) "/CauseController/deleteRelation" else "/CauseController/addRelation",
            "causeId" to "$from", "toId" to "$to",
        )

        owner.relate(first, first).andExpect(status().isBadRequest)
        owner.relate(first, root(otherCase)).andExpect(status().isBadRequest)
        owner.post("/CauseController/addRelation", "causeId" to "$first", "toId" to unknownId).andExpect(status().isNotFound)
        register("other@example.com").relate(first, second).andExpect(status().isForbidden)
        owner.relate(first, second, delete = true).andExpect(status().isNotFound)
        assertEquals(2, relationCount(case))

        owner.relate(first, second).andExpect(status().isOk)
        owner.relate(second, first, delete = true).andExpect(status().isOk)
        owner.relate(second, first, delete = true).andExpect(status().isNotFound)
        assertEquals(2, relationCount(case))
    }

    @Test
    fun `causes of a private case are moved only by its members`() {
        val owner = register("owner@example.com")
        val case = owner.createCase("Secret case", public = false)
        val cause = owner.addCause(case, root(case), "Moved")
        fun Browser.move(cause: String) = post("/CauseController/nodeMoved", "causeId" to cause, "x" to "5", "y" to "7")

        register("other@example.com").move("$cause").andExpect(status().isForbidden)
        Browser().move("$cause").andExpect(status().isForbidden)
        owner.move(unknownId).andExpect(status().isNotFound)
        owner.move("$cause").andExpect(status().isOk)

        assertEquals(listOf(5, 7), mainDb.queryForList("SELECT xCoordinate, yCoordinate FROM cause WHERE id = ?", cause).single().values.map { (it as Number).toInt() })
    }

    @Test
    fun `only the owner manages classifications, and only valid ones of the same case`() {
        val owner = register("owner@example.com")
        val member = register("member@example.com")
        val case = owner.createCase("Case", public = true)
        val otherCase = owner.createCase("Other case", public = true)
        owner.post("/rcacases/${case.id}/invite", "invitedEmail" to "member@example.com").andExpect(status().isOk)
        fun Browser.create(caseId: Long, type: String = "2", name: String = "Testing") = post(
            "/ClassificationController/createClassification",
            "rcaCaseId" to "$caseId", "type" to type, "name" to name, "abbreviation" to "", "explanation" to "",
        )
        fun Browser.edit(caseId: Long, id: Long, name: String = "Edited", type: String = "2") = post(
            "/ClassificationController/editClassification",
            "rcaCaseId" to "$caseId", "classificationId" to "$id", "type" to type, "name" to name,
            "abbreviation" to "", "explanation" to "",
        )
        fun Browser.remove(caseId: Long, id: Long) = post(
            "/ClassificationController/removeClassification", "rcaCaseId" to "$caseId", "classificationId" to "$id",
        )
        fun ResultActions.refused(message: String) = andExpect(jsonPath("$.error", containsString(message)))

        val testing = owner.create(case.id).andReturn().response.contentAsString.let { Regex("\"id\":(\\d+)").find(it)!!.groupValues[1].toLong() }
        val foreign = owner.create(otherCase.id, name = "Elsewhere").andReturn().response.contentAsString.let { Regex("\"id\":(\\d+)").find(it)!!.groupValues[1].toLong() }

        member.create(case.id).andExpect(status().isForbidden)
        member.edit(case.id, testing).andExpect(status().isForbidden)
        member.remove(case.id, testing).andExpect(status().isForbidden)
        Browser().create(case.id).andExpect(status().is3xxRedirection)
        owner.create(unknownId.toLong()).andExpect(status().isNotFound)
        owner.create(case.id, type = "3").refused("Invalid classification type")
        owner.create(case.id, name = " ").refused("name is required")
        owner.edit(case.id, testing, type = "0").refused("Invalid classification type")
        owner.edit(case.id, testing, name = "").refused("name is required")
        owner.edit(case.id, unknownId.toLong()).refused("Invalid classification ID")
        owner.edit(case.id, foreign).refused("Invalid classification ID")
        owner.remove(case.id, foreign).refused("Invalid classification ID")
        owner.remove(case.id, unknownId.toLong()).refused("Invalid classification ID")
        assertEquals(listOf("Testing"), cases.getClassificationsByCaseId(case.id).map { it.name })
        assertEquals(listOf("Elsewhere"), cases.getClassificationsByCaseId(otherCase.id).map { it.name })

        owner.edit(case.id, testing).andExpect(jsonPath("$.success").value(true))
        owner.remove(case.id, testing).andExpect(jsonPath("$.success").value(true))
        assertEquals(emptyList<String>(), cases.getClassificationsByCaseId(case.id).map { it.name })
    }

    @Test
    fun `anonymous visitors change a public case only when its owner allows it`() {
        val owner = register("owner@example.com")
        val member = register("member@example.com")
        val case = owner.createCase("Workshop", public = true)
        owner.post("/rcacases/${case.id}/invite", "invitedEmail" to "member@example.com").andExpect(status().isOk)
        val cause = owner.addCause(case, root(case), "Existing")
        val other = owner.addCause(case, root(case), "Other")
        val visitor = Browser()
        fun changes(): List<ResultActions> = listOf(
            visitor.post("/CauseController/addCause", "causeId" to "${root(case)}", "name" to "Anonymous idea"),
            visitor.post("/CauseController/nodeMoved", "causeId" to "$cause", "x" to "1", "y" to "2"),
            visitor.post("/CauseController/addRelation", "causeId" to "$cause", "toId" to "$other"),
            visitor.post("/CauseController/deleteRelation", "causeId" to "$cause", "toId" to "${root(case)}"),
            visitor.post("/CauseController/addCorrection", "causeId" to "$cause", "name" to "Fix", "description" to "Soon"),
            visitor.post("/CauseController/setClassifications", "causeId" to "$cause", "classifications" to ""),
        )
        fun Browser.allowAnonymous(allow: Boolean) = post(
            "/rcacases/${case.id}/edit",
            "caseName" to "Workshop", "isCasePublic" to "true", "anonymousEditing" to "$allow",
        )

        changes().forEach { it.andExpect(status().isForbidden) }
        member.allowAnonymous(true).andExpect(status().is3xxRedirection)
        changes().forEach { it.andExpect(status().isForbidden) }

        owner.allowAnonymous(true).andExpect(status().is3xxRedirection)
        changes().forEach { it.andExpect(status().isOk) }
        assertEquals(null, mainDb.queryForObject("SELECT creatorId FROM cause WHERE name = 'Anonymous idea'", Long::class.java))
        visitor.post("/CauseController/like", "causeId" to "$cause").andExpect(status().isForbidden)
        visitor.post("/CauseController/renameCause", "causeId" to "$cause", "name" to "Renamed").andExpect(status().isUnauthorized)
        visitor.post("/CauseController/deleteCause", "causeId" to "$cause").andExpect(status().isForbidden)

        owner.post(
            "/rcacases/${case.id}/edit",
            "caseName" to "Workshop", "isCasePublic" to "false", "anonymousEditing" to "true",
        ).andExpect(status().is3xxRedirection)
        visitor.post("/CauseController/addCause", "causeId" to "${root(case)}", "name" to "Too late").andExpect(status().isForbidden)
    }

    private fun root(case: CreatedCase): Long =
        mainDb.queryForObject("SELECT problemId FROM rcacase WHERE id = ?", Long::class.java, case.id)!!

    private fun causeNames(case: CreatedCase): List<String> =
        mainDb.queryForList("SELECT name FROM cause WHERE rcaCaseId = ? ORDER BY id", String::class.java, case.id).filterNotNull()

    private fun relationCount(case: CreatedCase): Int = mainDb.queryForObject(
        "SELECT COUNT(*) FROM relation r JOIN cause c ON c.id = r.causeFrom WHERE c.rcaCaseId = ?", Int::class.java, case.id,
    )!!

    private fun Browser.addCause(case: CreatedCase, parent: Long, name: String): Long {
        post("/CauseController/addCause", "causeId" to "$parent", "name" to name).andExpect(status().isOk)
        return mainDb.queryForObject(
            "SELECT MAX(id) FROM cause WHERE rcaCaseId = ? AND name = ?", Long::class.java, case.id, name,
        )!!
    }
}
