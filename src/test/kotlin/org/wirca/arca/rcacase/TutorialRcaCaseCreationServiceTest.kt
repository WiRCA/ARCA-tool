package org.wirca.arca.rcacase

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.anyLong
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.mockingDetails
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.CauseEventNode
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.cause.CorrectionRepository
import org.wirca.arca.cause.RelationRepository
import org.wirca.arca.classification.ClassificationDimensionId
import org.wirca.arca.classification.ClassificationRepository
import org.wirca.arca.user.User

class TutorialRcaCaseCreationServiceTest {
    @Test
    fun `creates legacy tutorial case scaffold and examples`() {
        val caseCreation = mock(RcaCaseCreationService::class.java)
        val causes = mock(CauseRepository::class.java)
        val classifications = mock(ClassificationRepository::class.java)
        val relations = mock(RelationRepository::class.java)
        val corrections = mock(CorrectionRepository::class.java)
        val user = User(id = 7L, email = "new@example.com", name = "New User", password = "hash")
        val root = Cause(id = 100L, name = "Tutorial RCA case", creatorId = 7L)
        val rcaCase = RcaCase(id = 50L, caseName = "Tutorial RCA case", problem = root)
        val expectedForm = RcaCaseForm(
            caseName = "Tutorial RCA case",
            problemName = "Tutorial RCA case",
            caseGoals = "To teach the use of the tool.",
            description = "A tutorial case to show different functionalities in the tool and to help get started.",
            companyName = "WiRCA",
            companyProducts = "",
            isMultinational = false,
            caseType = RcaCaseType.OTHER,
            companySize = CompanySize.TEN,
            isCasePublic = false,
        )
        `when`(caseCreation.create(expectedForm, user))
            .thenReturn(rcaCase)
        `when`(causes.createChild(anyLong(), anyString(), eq(7L)))
            .thenReturn(101L, 102L, 103L, 104L, 105L, 106L, 107L, 108L, 109L)
        `when`(causes.findEventNode(101L)).thenReturn(CauseEventNode(101L, "activity", 7L, 106, 106))
        `when`(causes.updateCoordinates(anyLong(), anyInt(), anyInt())).thenReturn(1)
        `when`(classifications.create(anyLong(), eq(7L), anyInt(), anyString(), anyString(), anyString()))
            .thenReturn(1L)
        `when`(relations.createByCauseIds(103L, 104L)).thenReturn(1)
        `when`(corrections.createForCause(anyLong(), anyString(), anyString())).thenReturn(1L)

        assertEquals(rcaCase, TutorialRcaCaseCreationService(caseCreation, causes, classifications, relations, corrections).createFor(user))

        verify(caseCreation).create(expectedForm, user)

        val names = mockingDetails(causes).invocations
            .filter { it.method.name == "createChild" }
            .map { it.arguments[1] as String }
        assertEquals(
            listOf(
                "The activity menu can be accessed by clicking on a node (like this one)",
                "Clicking on the arrow creates a relationship arrow between two nodes. After clicking the arrow click on the node to which you wish to make the relation from the initial node.",
                "Try adding a relation from this node to another node.",
                "This node has a relation to the node next to it.",
                "Clicking on the plus button creates a new node under the currently selected node",
                "Cause can be renamed by clicking pencil button",
                "Feel free to create a node! You can remove nodes you've created by using the Remove button (trashcan).",
                "Clicking on the light bulb allows to add corrective ideas to the node.",
                "This node has ideas added to it.",
            ),
            names,
        )
        assertEquals(
            8,
            mockingDetails(classifications).invocations.count { it.method.name == "create" },
        )
        assertEquals(
            listOf(
                ClassificationDimensionId.PROCESS_AREA,
                ClassificationDimensionId.PROCESS_AREA,
                ClassificationDimensionId.PROCESS_AREA,
                ClassificationDimensionId.CAUSE_CLASS,
                ClassificationDimensionId.CAUSE_CLASS,
                ClassificationDimensionId.CAUSE_CLASS,
                ClassificationDimensionId.CAUSE_CLASS,
                ClassificationDimensionId.CAUSE_CLASS,
            ).map { it.dimensionId },
            mockingDetails(classifications).invocations
                .filter { it.method.name == "create" }
                .map { it.arguments[2] as Int },
        )
        verify(relations).createByCauseIds(103L, 104L)
        verify(corrections).createForCause(109L, "Tutorial idea 1", "Description for the first idea")
        verify(corrections).createForCause(109L, "Tutorial idea 2", "Description for the second idea")
    }

    private fun anyInt(): Int = org.mockito.ArgumentMatchers.anyInt()
}
