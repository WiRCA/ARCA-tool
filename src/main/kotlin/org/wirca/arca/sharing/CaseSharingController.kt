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

import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.api.SharingApi
import org.wirca.arca.api.model.InvitationInput
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.rcacase.owns
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import org.wirca.arca.user.normalizeEmail
import org.wirca.arca.api.model.CaseParticipant as ApiCaseParticipant

/** JSON endpoints behind the sharing dialog of the case list. Only the case owner may use them. */
@RestController
class CaseSharingController(
    private val rcaCaseRepository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val sharingService: CaseSharingService,
) : SharingApi {
    override fun listCaseParticipants(urlHash: String): List<ApiCaseParticipant> {
        val (_, rcaCase) = requireOwnedCase(urlHash)
        return sharingService.participants(rcaCase.requireId()).map { it.toApi() }
    }

    override fun inviteToCase(urlHash: String, invitationInput: InvitationInput): ApiCaseParticipant {
        val (owner, rcaCase) = requireOwnedCase(urlHash)
        val email = normalizeEmail(invitationInput.email)
        if (email.length > MAX_EMAIL_LENGTH || !EMAIL.matches(email)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid email address")
        }
        val participant = sharingService.invite(owner, rcaCase, email)
            ?: throw ResponseStatusException(HttpStatus.BAD_GATEWAY, "The invitation could not be mailed")
        return participant.toApi()
    }

    override fun deleteCaseMember(urlHash: String, userId: Long) {
        val (_, rcaCase) = requireOwnedCase(urlHash)
        if (userId == rcaCase.ownerId) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "The owner always keeps access to the case")
        }
        remove(rcaCase, userId, invited = false)
    }

    override fun deleteInvitation(urlHash: String, invitationId: Long) {
        val (_, rcaCase) = requireOwnedCase(urlHash)
        remove(rcaCase, invitationId, invited = true)
    }

    private fun remove(rcaCase: RcaCase, id: Long, invited: Boolean) {
        val participant = sharingService.participants(rcaCase.requireId())
            .firstOrNull { it.id == id && it.invited == invited }
        if (participant == null || !sharingService.remove(rcaCase, participant.email, invited)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "The case is not shared with this person")
        }
    }

    private fun requireOwnedCase(urlHash: String): Pair<User, RcaCase> {
        val user = userRepository.currentUser()
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")
        val rcaCase = rcaCaseRepository.findWithoutCauses(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!user.owns(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only the case owner can manage sharing")
        }
        return user to rcaCase
    }

    private fun RcaCase.requireId(): Long =
        id ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")

    private fun CaseParticipant.toApi() =
        ApiCaseParticipant(id = requireNotNull(id), name = name, email = email, invited = invited)

    private companion object {
        const val MAX_EMAIL_LENGTH = 255
        val EMAIL = Regex("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+")
    }
}
