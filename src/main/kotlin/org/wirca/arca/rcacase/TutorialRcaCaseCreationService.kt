/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.wirca.arca.rcacase

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.cause.CorrectionRepository
import org.wirca.arca.cause.RelationRepository
import org.wirca.arca.classification.ClassificationDimensionId
import org.wirca.arca.classification.ClassificationRepository
import org.wirca.arca.user.User

@Service
class TutorialRcaCaseCreationService(
    private val caseCreationService: RcaCaseCreationService,
    private val causeRepository: CauseRepository,
    private val classificationRepository: ClassificationRepository,
    private val relationRepository: RelationRepository,
    private val correctionRepository: CorrectionRepository,
) {
    @Transactional(transactionManager = "mainDbTransactionManager")
    fun createFor(user: User): RcaCase {
        val userId = user.id ?: error("Cannot create a tutorial case for a user without an id")
        val rcaCase = caseCreationService.create(
            RcaCaseForm(
                caseName = CASE_NAME,
                problemName = CASE_NAME,
                caseGoals = "To teach the use of the tool.",
                description = "A tutorial case to show different functionalities in the tool and to help get started.",
                companyName = "WiRCA",
                companyProducts = "",
                isMultinational = false,
                caseType = RcaCaseType.OTHER,
                companySize = CompanySize.TEN,
                isCasePublic = false,
            ),
            user,
        )
        val caseId = rcaCase.id ?: error("Tutorial RCA case has no id")
        val rootId = rcaCase.problem?.id ?: error("Tutorial RCA case has no root cause")

        CLASSIFICATIONS.forEach { classification ->
            check(
                classificationRepository.create(
                    caseId = caseId,
                    creatorId = userId,
                    type = classification.dimension.dimensionId,
                    name = classification.name,
                    abbreviation = classification.abbreviation,
                    explanation = classification.explanation,
                ) != null
            ) { "Could not create tutorial classification ${classification.name}" }
        }

        val activity = child(rootId, "The activity menu can be accessed by clicking on a node (like this one)", userId)
        // The Play application wrote these as offsets from the parent; the graph uses absolute coordinates.
        place(activity, 0, 100)

        val relationshipTop = child(
            activity,
            "Clicking on the arrow creates a relationship arrow between two nodes. After clicking the arrow click on the node to which you wish to make the relation from the initial node.",
            userId,
        ).also { place(it, 0, 260) }
        val relationshipTo = child(relationshipTop, "Try adding a relation from this node to another node.", userId)
            .also { place(it, 0, 510) }
        val relationshipFrom = child(relationshipTop, "This node has a relation to the node next to it.", userId)
            .also { place(it, -200, 510) }
        check(relationRepository.createByCauseIds(relationshipTo, relationshipFrom) == 1) {
            "Could not create tutorial cross-relation"
        }

        val addCause = child(
            activity,
            "Clicking on the plus button creates a new node under the currently selected node",
            userId,
        ).also { place(it, -360, 260) }
        child(addCause, "Cause can be renamed by clicking pencil button", userId).also { place(it, -240, 420) }
        child(
            addCause,
            "Feel free to create a node! You can remove nodes you've created by using the Remove button (trashcan).",
            userId,
        ).also { place(it, -540, 420) }
        val correctiveIdea = child(
            activity,
            "Clicking on the light bulb allows to add corrective ideas to the node.",
            userId,
        ).also { place(it, 180, 260) }
        val hasIdeas = child(correctiveIdea, "This node has ideas added to it.", userId).also { place(it, 310, 400) }

        check(correctionRepository.createForCause(hasIdeas, "Tutorial idea 1", "Description for the first idea") != null)
        check(correctionRepository.createForCause(hasIdeas, "Tutorial idea 2", "Description for the second idea") != null)
        return rcaCase
    }

    private fun child(parentId: Long, name: String, creatorId: Long): Long =
        causeRepository.createChild(parentId, name, creatorId)

    private fun place(causeId: Long, x: Int, y: Int) {
        check(causeRepository.updateCoordinates(causeId, x, y) == 1) {
            "Could not place tutorial cause $causeId"
        }
    }

    private data class TutorialClassification(
        val name: String,
        val dimension: ClassificationDimensionId,
        val explanation: String,
        val abbreviation: String,
    )

    companion object {
        private const val CASE_NAME = "Tutorial RCA case"

        private val CLASSIFICATIONS = listOf(
            TutorialClassification("Management", ClassificationDimensionId.PROCESS_AREA, "Problems in Management", "MA"),
            TutorialClassification("Software Testing", ClassificationDimensionId.PROCESS_AREA, "Problems in Testing", "ST"),
            TutorialClassification("Implementation Work", ClassificationDimensionId.PROCESS_AREA, "Problems in Implementation", "IM"),
            TutorialClassification("Work Practices", ClassificationDimensionId.CAUSE_CLASS, "Problems in Work Practices", "WP"),
            TutorialClassification("Methods", ClassificationDimensionId.CAUSE_CLASS, "Problems in Methods", "ME"),
            TutorialClassification("Task Priority", ClassificationDimensionId.CAUSE_CLASS, "Problems in Task Prioritising", "TP"),
            TutorialClassification("Monitoring", ClassificationDimensionId.CAUSE_CLASS, "Problems in Monitoring", "MO"),
            TutorialClassification("Co-operation", ClassificationDimensionId.CAUSE_CLASS, "Problems in Co-operation", "CO"),
        )
    }
}
