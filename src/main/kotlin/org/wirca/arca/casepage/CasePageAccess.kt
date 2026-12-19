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

package org.wirca.arca.casepage

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rcacase.RcaCase
import org.wirca.arca.rcacase.RcaCaseRepository
import org.wirca.arca.rcacase.canView
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.user.PrivateCaseLoginSuccessHandler
import org.wirca.arca.user.UserRepository

/** Access rules shared by the pages of one case. */
@Component
class CasePageAccess(
    private val repository: RcaCaseRepository,
    private val userRepository: UserRepository,
) {
    /**
     * Returns null when an anonymous visitor has to log in first; the controller should then return
     * [LOGIN_REDIRECT]. After logging in the visitor is taken to the case.
     */
    fun findCase(urlHash: String, request: HttpServletRequest): RcaCase? {
        val rcaCase = repository.getRcaCase(urlHash)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "RCA case not found")
        val user = userRepository.currentUser()
        if (user.canView(rcaCase)) return rcaCase
        if (user != null) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        request.getSession(true).setAttribute(PrivateCaseLoginSuccessHandler.PRIVATE_CASE_URL_HASH, urlHash)
        return null
    }

    companion object {
        const val LOGIN_REDIRECT = "redirect:/"
    }
}
