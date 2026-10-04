package org.wirca.arca.rca

import org.springframework.stereotype.Service
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import java.time.LocalDateTime
import java.util.UUID

@Service
class RcaCaseCreationService(
    private val rcaCaseRepository: RcaCaseRepository,
    private val causeRepository: CauseRepository,
    private val userRepository: UserRepository,
) {
    fun create(form: RcaCaseForm, creator: User): RcaCase {
        val ownerId = creator.id ?: error("Cannot create an RCA case for a user without an id")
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
            ownerId = ownerId,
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
        if (creator.addRcaCase(caseId)) {
            userRepository.save(creator)
        }
        return rcaCase
    }
}
