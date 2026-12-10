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

package org.wirca.arca.rca

import org.springframework.security.core.context.SecurityContextHolder
import org.wirca.arca.user.User
import org.wirca.arca.user.UserRepository

/** The signed-in account, or null for anonymous visitors. */
fun UserRepository.currentUser(): User? {
    val authentication = SecurityContextHolder.getContext().authentication ?: return null
    if (!authentication.isAuthenticated || authentication.name == "anonymousUser") return null
    return findByEmail(authentication.name).orElse(null)
}

/** The case owner, who alone may share the case and change its visibility. */
fun User?.owns(rcaCase: RcaCase): Boolean =
    this?.id != null && id == rcaCase.ownerId

/** The owner or a user the case has been shared with. */
fun User?.isMemberOf(rcaCase: RcaCase): Boolean =
    owns(rcaCase) || (this != null && rcaCase.id in caseIds)

/** Public cases are visible to everyone, including anonymous visitors. */
fun User?.canView(rcaCase: RcaCase): Boolean =
    rcaCase.isCasePublic || isMemberOf(rcaCase)
