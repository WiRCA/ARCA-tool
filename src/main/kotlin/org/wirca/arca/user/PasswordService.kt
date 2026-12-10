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
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.Locale
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.MessageSource
import org.springframework.core.task.TaskExecutor
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.wirca.arca.config.LegacyAwarePasswordEncoder

/** Changes passwords, either with the current password or with a link that is mailed to the user. */
@Service
class PasswordService(
    private val userRepository: UserRepository,
    private val resetRepository: PasswordResetRepository,
    private val userSessions: UserSessions,
    private val mail: OutgoingMail,
    private val messageSource: MessageSource,
    @Qualifier("applicationTaskExecutor") private val taskExecutor: TaskExecutor,
    @Qualifier("userTransactionManager") transactionManager: PlatformTransactionManager,
    @Value("\${arca.base-url}") private val baseUrl: String,
) {
    private val transaction = TransactionTemplate(transactionManager)
    private val random = SecureRandom()

    /** Works in the background, so that the response time does not tell whether the address has an account. */
    fun requestReset(email: String, locale: Locale) {
        taskExecutor.execute {
            val user = userRepository.findByEmail(email).orElse(null) ?: return@execute
            val link = createResetLink(user) ?: return@execute
            mail.send(
                to = user.email,
                subject = messageSource.getMessage("password.mail.subject", null, locale),
                text = messageSource.getMessage("password.mail.text", arrayOf(link), locale),
            )
        }
    }

    /** Returns null if the user has already got enough mails for now. */
    fun createResetLink(user: User): String? {
        val userId = requireNotNull(user.id)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(TOKEN_BYTES).also(random::nextBytes))
        val replaced = transaction.execute {
            // Simultaneous requests for the same user have to be counted one after the other.
            userRepository.findForUpdate(userId)
            val reset = resetRepository.findById(userId).orElseGet { PasswordReset(userId) }
            reset.replaceLink(hash(token), Instant.now()).also { if (it) resetRepository.save(reset) }
        }
        return if (replaced == true) "${baseUrl.trimEnd('/')}/password/reset/$token" else null
    }

    fun isValidResetToken(token: String): Boolean =
        resetRepository.findUserId(hash(token), Instant.now()) != null

    /** Returns false if the link is not valid any more. */
    fun resetPassword(token: String, newPassword: String): Boolean {
        val user = transaction.execute {
            val now = Instant.now()
            val userId = resetRepository.findUserId(hash(token), now) ?: return@execute null
            if (resetRepository.use(hash(token), now) != 1) return@execute null
            userRepository.findForUpdate(userId)?.apply { changePassword(newPassword) }
        } ?: return false
        userSessions.end(user.email)
        return true
    }

    /** Returns false if the current password is wrong. The given session stays signed in. */
    fun changePassword(userId: Long, currentPassword: String, newPassword: String, sessionId: String): Boolean {
        val user = transaction.execute {
            val user = userRepository.findForUpdate(userId) ?: return@execute null
            if (!LegacyAwarePasswordEncoder.matches(currentPassword, user.password)) return@execute null
            user.changePassword(newPassword)
            resetRepository.cancel(userId)
            user
        } ?: return false
        userSessions.end(user.email, exceptSessionId = sessionId)
        return true
    }

    private fun hash(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val TOKEN_BYTES = 32
    }
}
