package org.wirca.arca.user

import java.util.Optional
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface InvitationRepository : JpaRepository<Invitation, Long> {
    /** Ignores case, like the MySQL database of the Play application did. */
    @Query("select i from Invitation i where lower(i.email) = lower(:email)")
    fun findByEmail(email: String): Optional<Invitation>

    @Query("select i from Invitation i where :caseId member of i.caseIds order by i.id")
    fun findByCaseId(caseId: Long): List<Invitation>
}
