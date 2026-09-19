package org.wirca.arca.user

import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import java.security.SecureRandom
import java.util.LinkedHashSet

@Entity
@Table(name = "invitation")
class Invitation(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(nullable = false, unique = true, length = 255)
    var hash: String = generateHash(),

    @Column(nullable = false, unique = true, length = 255)
    var email: String = "",

    @ElementCollection
    @CollectionTable(name = "invitationCases", joinColumns = [JoinColumn(name = "invitationId", nullable = false)])
    @Column(name = "caseId")
    var caseIds: MutableSet<Long> = linkedSetOf()
) {
    fun addCase(rcaCaseId: Long): Long {
        caseIds.add(rcaCaseId)
        return rcaCaseId
    }

    fun removeCase(rcaCaseId: Long) {
        caseIds.remove(rcaCaseId)
    }

    override fun toString(): String = "Invitation(email='$email')"

    companion object {
        private const val HASH_LENGTH = 10

        private fun generateHash(): String {
            val secureRandom = SecureRandom()
            val bytes = ByteArray(HASH_LENGTH)
            secureRandom.nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it) }.uppercase().take(HASH_LENGTH)
        }
    }
}
