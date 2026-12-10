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

import org.slf4j.LoggerFactory
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Value
import org.springframework.mail.MailException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.stereotype.Component

/**
 * Sends plain text mail.
 *
 * Without `spring.mail.host` there is no mail sender and the text is written to the log instead, like the mock SMTP
 * server of the Play application did.
 */
@Component
class OutgoingMail(
    private val mailSender: ObjectProvider<JavaMailSender>,
    @Value("\${arca.mail.from}") private val from: String,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Returns false if the mail server did not accept the message. */
    fun send(to: String, subject: String, text: String): Boolean {
        val sender = mailSender.ifAvailable
        if (sender == null) {
            logger.warn("No mail server is configured. Mail to {}:\n{}", to, text)
            return true
        }
        val message = SimpleMailMessage()
        message.from = from
        message.setTo(to)
        message.subject = subject.replace(Regex("[\\r\\n]+"), " ")
        message.text = text
        return try {
            sender.send(message)
            true
        } catch (exception: MailException) {
            logger.error("Sending mail failed", exception)
            false
        }
    }
}
