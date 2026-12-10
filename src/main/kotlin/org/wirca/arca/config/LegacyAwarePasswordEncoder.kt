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

package org.wirca.arca.config

import java.security.MessageDigest
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder

/**
 * Stores new passwords as salted PBKDF2 and still verifies the unsalted hex digests already in the user database:
 * SHA-1 written by the Play application and SHA-256 written by earlier versions of the Spring application.
 *
 * Old digests report [upgradeEncoding], so Spring Security replaces them on the next successful login.
 */
object LegacyAwarePasswordEncoder : PasswordEncoder {
    private const val PREFIX = "{pbkdf2}"
    private const val SHA1_HEX_LENGTH = 40
    private const val SHA256_HEX_LENGTH = 64

    private val current = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8()

    override fun encode(rawPassword: CharSequence?): String? =
        rawPassword?.let { PREFIX + current.encode(it) }

    override fun matches(rawPassword: CharSequence?, encodedPassword: String?): Boolean {
        if (rawPassword == null || encodedPassword.isNullOrEmpty()) return false
        if (encodedPassword.startsWith(PREFIX)) {
            return current.matches(rawPassword, encodedPassword.removePrefix(PREFIX))
        }
        val algorithm = when (encodedPassword.length) {
            SHA1_HEX_LENGTH -> "SHA-1"
            SHA256_HEX_LENGTH -> "SHA-256"
            else -> return false
        }
        val digest = MessageDigest.getInstance(algorithm)
            .digest(rawPassword.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return MessageDigest.isEqual(digest.toByteArray(), encodedPassword.lowercase().toByteArray())
    }

    override fun upgradeEncoding(encodedPassword: String?): Boolean =
        encodedPassword != null && !encodedPassword.startsWith(PREFIX)
}
