package org.wirca.arca.user

import java.time.Instant
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query

interface PasswordResetRepository : JpaRepository<PasswordReset, Long> {
    @Query("select r.userId from PasswordReset r where r.tokenHash = :tokenHash and r.expires > :now")
    fun findUserId(tokenHash: String, now: Instant): Long?

    /** Returns 0 if the link has already been used, also when that happens at the same moment. */
    @Modifying
    @Query("update PasswordReset r set r.tokenHash = null where r.tokenHash = :tokenHash and r.expires > :now")
    fun use(tokenHash: String, now: Instant): Int

    @Modifying
    @Query("update PasswordReset r set r.tokenHash = null where r.userId = :userId")
    fun cancel(userId: Long): Int
}
