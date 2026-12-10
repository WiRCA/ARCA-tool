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

import java.security.MessageDigest
import java.util.Base64

/** The token in an invitation link: the Base64 form of the hex digest of the stored invitation hash. */
object InvitationToken {
    fun create(invitationHash: String): String = encode(invitationHash, "SHA-256")

    /** Also accepts SHA-1 tokens, which the Play application mailed out. */
    fun matches(invitationHash: String, token: String): Boolean {
        if (token.isBlank()) return false
        val provided = token.toByteArray(Charsets.UTF_8)
        val sha256Matches = MessageDigest.isEqual(encode(invitationHash, "SHA-256").toByteArray(), provided)
        val sha1Matches = MessageDigest.isEqual(encode(invitationHash, "SHA-1").toByteArray(), provided)
        return sha256Matches || sha1Matches
    }

    private fun encode(invitationHash: String, algorithm: String): String {
        val digestHex = MessageDigest.getInstance(algorithm)
            .digest(invitationHash.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Base64.getEncoder().encodeToString(digestHex.toByteArray(Charsets.UTF_8))
    }
}
