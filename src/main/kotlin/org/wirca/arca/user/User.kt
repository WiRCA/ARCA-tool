package org.wirca.arca.user

import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import java.security.MessageDigest
import java.util.SortedSet
import java.util.TreeSet

@Entity
@Table(name = "\"user\"")
class User(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @Column(nullable = false, unique = true, length = 255)
    var email: String = "",

    @Column(nullable = false, length = 64)
    var name: String = "",

    @Column(nullable = false)
    var password: String = "",

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "usercases", joinColumns = [JoinColumn(name = "userId", nullable = false)])
    @Column(name = "caseId", nullable = false)
    var caseIds: SortedSet<Long> = TreeSet()
) {

    constructor(email: String, password: String) : this(
        email = email,
        name = email.substringBefore('@').ifEmpty { email },
        password = hashPassword(password),
        caseIds = TreeSet()
    )

    fun changePassword(newPassword: String) {
        password = hashPassword(newPassword)
    }

    fun addRcaCase(caseId: Long): Boolean = caseIds.add(caseId)

    fun removeRcaCase(caseId: Long): Boolean = caseIds.remove(caseId)

    fun canAccessCase(caseId: Long): Boolean = caseId in caseIds

    override fun toString(): String = "$name ($id, $email)"

    companion object {
        private fun hashPassword(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest(value.toByteArray(Charsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
