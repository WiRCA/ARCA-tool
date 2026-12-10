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

import jakarta.servlet.http.HttpSession
import jakarta.servlet.http.HttpSessionAttributeListener
import jakarta.servlet.http.HttpSessionBindingEvent
import java.util.concurrent.ConcurrentHashMap
import org.springframework.security.core.context.SecurityContext
import org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY
import org.springframework.stereotype.Component

/**
 * Knows the sessions of signed-in users, so that they can be ended. Sessions are in the memory of the application, and
 * so is this. The servlet container tells about every way to sign in or out, because all of them change the attribute
 * in which Spring Security keeps the user.
 */
@Component
class UserSessions : HttpSessionAttributeListener {
    private val emails = ConcurrentHashMap<HttpSession, String>()

    override fun attributeAdded(event: HttpSessionBindingEvent) = update(event)

    // The event has the old value; the session has the new one.
    override fun attributeReplaced(event: HttpSessionBindingEvent) = update(event)

    override fun attributeRemoved(event: HttpSessionBindingEvent) {
        if (event.name == SPRING_SECURITY_CONTEXT_KEY) emails.remove(event.session)
    }

    fun end(email: String, exceptSessionId: String? = null) {
        emails.filterValues { it == email }.keys.forEach { session ->
            try {
                if (session.id != exceptSessionId) session.invalidate()
            } catch (_: IllegalStateException) {
                // It ended at the same moment.
            }
        }
    }

    private fun update(event: HttpSessionBindingEvent) {
        if (event.name != SPRING_SECURITY_CONTEXT_KEY) return
        val context = event.session.getAttribute(SPRING_SECURITY_CONTEXT_KEY) as? SecurityContext
        val email = context?.authentication?.name
        if (email == null) emails.remove(event.session) else emails[event.session] = email
    }
}
