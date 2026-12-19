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

package org.wirca.arca.sharing

import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.user.Invitation
import org.wirca.arca.user.InvitationMailer
import org.wirca.arca.user.InvitationRepository
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

/** A person with access to a case: a registered user, or somebody whose invitation is still pending. */
data class CaseParticipant(
    val id: Long?,
    val name: String,
    val email: String,
    val invited: Boolean,
)

/** Grants and revokes access to a case. Callers are responsible for checking that the current user owns the case. */
@Service
class CaseSharingService(
    private val userRepository: UserRepository,
    private val invitationRepository: InvitationRepository,
    private val invitationMailer: InvitationMailer,
    @Qualifier("userTransactionManager") transactionManager: PlatformTransactionManager,
) {
    private val transaction = TransactionTemplate(transactionManager)

    @Transactional(transactionManager = "userTransactionManager", readOnly = true)
    fun participants(caseId: Long): List<CaseParticipant> =
        userRepository.findByCaseId(caseId).map { it.toParticipant() } +
            invitationRepository.findByCaseId(caseId).map { it.toParticipant() }

    /**
     * Returns null if the invitation mail could not be sent, in which case the person does not get the case.
     *
     * The mail is sent between two transactions, so that a slow mail server does not keep database connections reserved.
     */
    fun invite(inviter: User, rcaCase: RcaCase, email: String): CaseParticipant? {
        val caseId = requireNotNull(rcaCase.id)
        var existing: CaseParticipant? = null
        // The link contains the invitation id, so save first; the case is added once the mail is on its way.
        val invitation = transaction.execute {
            existing = shareWithUser(caseId, email)
            if (existing != null) return@execute null
            val invitation = invitationRepository.findByEmail(email)
                .orElseGet { invitationRepository.save(Invitation(email = email)) }
            if (caseId in invitation.caseIds) existing = invitation.toParticipant()
            invitation
        }
        if (existing != null || invitation == null) return existing

        if (!invitationMailer.sendInvitation(inviter, invitation, rcaCase)) return null

        return transaction.execute {
            val saved = invitationRepository.findById(requireNotNull(invitation.id)).orElse(null)
            if (saved == null) {
                // The person signed up with an earlier link while the mail was being sent.
                shareWithUser(caseId, email)
            } else {
                saved.addCase(caseId)
                invitationRepository.save(saved).toParticipant()
            }
        }
    }

    private fun shareWithUser(caseId: Long, email: String): CaseParticipant? {
        val user = userRepository.findByEmail(email).orElse(null) ?: return null
        if (user.addRcaCase(caseId)) userRepository.save(user)
        return user.toParticipant()
    }

    /** Returns false if there was nothing to remove. The owner always keeps access. */
    @Transactional(transactionManager = "userTransactionManager")
    fun remove(rcaCase: RcaCase, email: String, isInvitation: Boolean): Boolean {
        val caseId = requireNotNull(rcaCase.id)
        if (isInvitation) {
            val invitation = invitationRepository.findByEmail(email).orElse(null) ?: return false
            if (caseId !in invitation.caseIds) return false
            invitation.removeCase(caseId)
            invitationRepository.save(invitation)
            return true
        }
        val user = userRepository.findByEmail(email).orElse(null) ?: return false
        if (user.id == rcaCase.ownerId || !user.removeRcaCase(caseId)) return false
        userRepository.save(user)
        return true
    }

    private fun User.toParticipant() = CaseParticipant(id, name, email, invited = false)

    private fun Invitation.toParticipant() = CaseParticipant(id, "", email, invited = true)
}
