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
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.rcacase.owns
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository
import org.wirca.arca.user.normalizeEmail

/** JSON endpoints behind the sharing dialog of the case list. Only the case owner may use them. */
@RestController
@RequestMapping("/rcacases/{rcaCaseId}")
class CaseSharingController(
    private val rcaCaseRepository: RcaCaseRepository,
    private val userRepository: UserRepository,
    private val sharingService: CaseSharingService,
) {
    @GetMapping("/users")
    fun users(@PathVariable rcaCaseId: Long): List<CaseParticipant> {
        requireOwnedCase(rcaCaseId)
        return sharingService.participants(rcaCaseId)
    }

    @PostMapping("/invite")
    fun invite(@PathVariable rcaCaseId: Long, @RequestParam invitedEmail: String): Map<String, Any?> {
        val (owner, rcaCase) = requireOwnedCase(rcaCaseId)
        val email = normalizeEmail(invitedEmail)
        if (email.length > MAX_EMAIL_LENGTH || !EMAIL.matches(email)) {
            return mapOf("error" to "invalidEmail")
        }
        val participant = sharingService.invite(owner, rcaCase, email)
            ?: return mapOf("error" to "mailFailed")
        return mapOf("participant" to participant)
    }

    @PostMapping("/users/remove")
    fun remove(
        @PathVariable rcaCaseId: Long,
        @RequestParam email: String,
        @RequestParam(defaultValue = "false") invited: Boolean,
    ): Map<String, Boolean> {
        val (_, rcaCase) = requireOwnedCase(rcaCaseId)
        return mapOf("success" to sharingService.remove(rcaCase, email, invited))
    }

    private fun requireOwnedCase(rcaCaseId: Long): Pair<User, RcaCase> {
        val user = userRepository.currentUser()
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required")
        val rcaCase = rcaCaseRepository.findWithoutCauses(rcaCaseId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        if (!user.owns(rcaCase)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Only the case owner can manage sharing")
        }
        return user to rcaCase
    }

    private companion object {
        const val MAX_EMAIL_LENGTH = 255
        val EMAIL = Regex("[^\\s@,;<>]+@[^\\s@,;<>]+\\.[^\\s@,;<>]+")
    }
}
