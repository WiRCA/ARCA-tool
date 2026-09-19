package org.wirca.arca.user

import org.springframework.data.jpa.repository.JpaRepository
import java.util.Optional

interface InvitationRepository : JpaRepository<Invitation, Long> {
    fun findByEmail(email: String): Optional<Invitation>
    fun findByHash(hash: String): Optional<Invitation>
}
