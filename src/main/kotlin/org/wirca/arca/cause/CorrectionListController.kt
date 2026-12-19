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

package org.wirca.arca.cause

import org.springframework.http.HttpStatus
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.server.ResponseStatusException
import org.wirca.arca.rcacase.currentUser
import org.wirca.arca.user.UserRepository

/** The corrective actions of a cause, as the HTML that the case page shows in its dialog. */
@Controller
class CorrectionListController(
    private val correctionRepository: CorrectionRepository,
    private val causeRepository: CauseRepository,
    private val userRepository: UserRepository,
) {
    @GetMapping("/causes/{causeId}/corrections")
    fun corrections(@PathVariable causeId: Long, model: Model): String {
        val access = causeRepository.findAccess(causeId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Cause not found")
        val user = userRepository.currentUser()
        val userId = user?.id
        if (!access.isCasePublic && (userId == null || (access.caseOwnerId != userId && access.caseId !in user.caseIds))) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this RCA case")
        }
        model.addAttribute("corrections", correctionRepository.findByCauseId(causeId, userId))
        model.addAttribute("canLikeCorrections", userId != null)
        return "CorrectionController/getCorrections"
    }
}
