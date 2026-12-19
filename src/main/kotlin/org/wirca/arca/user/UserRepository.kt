package org.wirca.arca.user

import jakarta.persistence.LockModeType
import java.util.Optional
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.transaction.annotation.Transactional

/** The form in which the addresses of new accounts and invitations are saved. */
fun normalizeEmail(email: String): String = email.trim().lowercase()

interface UserRepository : JpaRepository<User, Long> {
    /** Ignores case, like the MySQL database of the Play application did. */
    @Query("select u from User u where lower(u.email) = lower(:email)")
    fun findByEmail(email: String): Optional<User>

    @Query("select u from User u where :caseId member of u.caseIds order by u.id")
    fun findByCaseId(caseId: Long): List<User>

    /** Makes other transactions that call this for the same user wait until this one ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    fun findForUpdate(id: Long): User?

    /**
     * Adds the case to the cases of the user as they are now. Saving a user that was loaded earlier would undo
     * sharing changes made since then.
     */
    @Transactional(transactionManager = "userTransactionManager")
    fun addCase(userId: Long, caseId: Long) {
        val user = findForUpdate(userId) ?: error("User $userId does not exist")
        user.addRcaCase(caseId)
    }
}
