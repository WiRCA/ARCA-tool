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

package org.wirca.arca.user

import jakarta.servlet.http.HttpServletRequest
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.userdetails.User as SpringUser
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.wirca.arca.rcacase.RcaCaseRepository

@Controller
class UserController(
    private val userRepository: UserRepository,
    private val rcaCaseRepository: RcaCaseRepository,
) {

    @GetMapping("/user", "/UserController/index")
    fun userIndex(
        @AuthenticationPrincipal principal: SpringUser,
        model: Model,
        request: HttpServletRequest,
    ): String {
        request.getSession(false)?.setAttribute("activePage", "index")

        val account = userRepository.findByEmail(principal.username).orElse(null)
            ?: return "redirect:/"
        val cases = rcaCaseRepository.findAllById(account.caseIds)
        val ownerNames = userRepository.findAllById(cases.map { it.ownerId }.distinct()).associate { it.id to it.name }

        model.addAttribute("user", account)
        model.addAttribute("cases", cases)
        model.addAttribute("ownerNames", ownerNames)
        return "UserController/index"
    }
}
