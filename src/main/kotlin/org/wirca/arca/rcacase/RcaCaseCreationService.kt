package org.wirca.arca.rcacase

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.wirca.arca.cause.CauseRepository
import org.wirca.arca.classification.ClassificationRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.time.LocalDateTime
import java.util.UUID

@Service
class RcaCaseCreationService(
    private val rcaCaseRepository: RcaCaseRepository,
    private val causeRepository: CauseRepository,
    private val userRepository: UserRepository,
    private val classificationRepository: ClassificationRepository,
) {
    /**
     * Creates the case and its root problem and adds the case to its creator. The membership is saved before the
     * case is committed, so a failure in the user database leaves no case behind.
     */
    @Transactional(transactionManager = "mainDbTransactionManager")
    fun create(form: RcaCaseForm, creator: User): RcaCase {
        val ownerId = creator.id ?: error("Cannot create an RCA case for a user without an id")
        val importedCase = form.importId
            ?.let { rcaCaseRepository.findWithoutCauses(it) }
            ?.takeIf(creator::canView)
        val now = LocalDateTime.now()
        val rcaCase = RcaCase(
            caseName = form.caseName.trim(),
            URLHash = UUID.randomUUID().toString(),
            caseTypeValue = form.caseType ?: RcaCaseType.OTHER,
            companySizeValue = form.companySize ?: CompanySize.MORE,
            caseGoals = form.caseGoals,
            description = form.description,
            companyName = form.companyName,
            companyProducts = form.companyProducts,
            isMultinational = form.isMultinational,
            isCasePublic = form.isCasePublic,
            anonymousEditing = form.anonymousEditing,
            ownerId = ownerId,
            importId = importedCase?.id,
            created = now,
            updated = now,
        )
        rcaCaseRepository.save(rcaCase)
        val caseId = rcaCase.id ?: error("Creating RCA case returned no generated id")
        val problemName = form.problemName.trim().ifEmpty { rcaCase.caseName }
        val problem = causeRepository.createRoot(caseId, problemName, ownerId)
        problem.rcaCase = rcaCase
        rcaCase.problem = problem
        rcaCase.causes.add(problem)
        rcaCaseRepository.update(rcaCase)
        importedCase?.id?.let(rcaCaseRepository::getClassificationsByCaseId)?.forEach { classification ->
            classificationRepository.create(
                caseId,
                ownerId,
                classification.classificationDimension,
                classification.name,
                classification.abbreviation,
                classification.explanation,
            )
        }
        if (creator.addRcaCase(caseId)) {
            userRepository.save(creator)
        }
        return rcaCase
    }
}
