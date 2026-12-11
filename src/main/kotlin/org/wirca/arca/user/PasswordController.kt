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
import jakarta.servlet.http.HttpServletResponse
import org.wirca.arca.rcacase.currentUser
import java.util.Locale
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam

@Controller
@RequestMapping("/password")
class PasswordController(
    private val passwordService: PasswordService,
    private val userRepository: UserRepository,
) {
    @GetMapping("/forgot")
    fun forgot(): String = "PasswordController/forgot"

    /** Answers in the same way whether the address has an account or not. */
    @PostMapping("/forgot")
    fun sendLink(@RequestParam email: String, locale: Locale): String {
        passwordService.requestReset(email.trim(), locale)
        return "redirect:/password/forgot?sent"
    }

    @GetMapping("/reset/{token}")
    fun reset(@PathVariable token: String, model: Model, response: HttpServletResponse): String {
        // The address of this page must not be sent to the servers that its links and images point to.
        response.setHeader("Referrer-Policy", "no-referrer")
        model.addAttribute("valid", passwordService.isValidResetToken(token))
        return "PasswordController/reset"
    }

    @PostMapping("/reset/{token}")
    fun saveReset(
        @PathVariable token: String,
        @RequestParam newPassword: String,
        @RequestParam passwordConfirmation: String,
        model: Model,
        response: HttpServletResponse,
    ): String {
        newPasswordError(newPassword, passwordConfirmation)?.let { error ->
            model.addAttribute("error", error)
            return reset(token, model, response)
        }
        if (!passwordService.resetPassword(token, newPassword)) return reset(token, model, response)
        return "redirect:/?passwordChanged"
    }

    @GetMapping("/change")
    fun change(): String = "PasswordController/change"

    @PostMapping("/change")
    fun saveChange(
        @RequestParam currentPassword: String,
        @RequestParam newPassword: String,
        @RequestParam passwordConfirmation: String,
        model: Model,
        request: HttpServletRequest,
    ): String {
        val userId = userRepository.currentUser()?.id ?: return "redirect:/"
        val error = newPasswordError(newPassword, passwordConfirmation)
            ?: "password.wrongCurrent".takeUnless {
                passwordService.changePassword(userId, currentPassword, newPassword, request.getSession(true).id)
            }
        if (error != null) {
            model.addAttribute("error", error)
            return "PasswordController/change"
        }
        request.changeSessionId()
        return "redirect:/password/change?changed"
    }

    private fun newPasswordError(password: String, confirmation: String): String? = when {
        password.isBlank() -> "register.passwordRequired"
        password != confirmation -> "register.passwordsDidNotMatch"
        else -> null
    }
}
