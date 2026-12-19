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

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Duration
import java.time.Instant

/** The password reset link of a user. There is one row for each user, so a new link replaces the earlier one. */
@Entity
@Table(name = "passwordreset")
class PasswordReset(
    @Id
    var userId: Long = 0L,

    /** Hash of the token in the link, or null when the link has been used. */
    @Column(length = 64)
    var tokenHash: String? = null,

    var expires: Instant = Instant.EPOCH,
    var countedSince: Instant = Instant.EPOCH,
    var mailCount: Int = 0,
) {
    /** Returns false, and leaves the earlier link as it is, if the user has already got enough mails. */
    fun replaceLink(newTokenHash: String, now: Instant): Boolean {
        if (!now.isBefore(countedSince + COUNTING_PERIOD)) {
            countedSince = now
            mailCount = 0
        }
        if (mailCount >= MAX_MAILS) return false
        mailCount++
        tokenHash = newTokenHash
        expires = now + VALIDITY
        return true
    }

    companion object {
        const val MAX_MAILS = 3
        val COUNTING_PERIOD: Duration = Duration.ofHours(1)
        val VALIDITY: Duration = Duration.ofHours(1)
    }
}
