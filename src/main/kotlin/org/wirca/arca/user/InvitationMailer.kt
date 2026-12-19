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

import org.wirca.arca.rcacase.RcaCase
import java.nio.charset.StandardCharsets
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.util.UriUtils

/** Mails invitation links to people who do not have an account yet. */
@Component
class InvitationMailer(
    private val mail: OutgoingMail,
    @Value("\${arca.base-url}") private val baseUrl: String,
) {
    /** Returns false if the mail server rejected the message. */
    fun sendInvitation(inviter: User, invitation: Invitation, rcaCase: RcaCase): Boolean {
        val inviterName = inviter.name.ifBlank { inviter.email }
        return mail.send(
            to = invitation.email,
            subject = "$inviterName invited You to Root Cause Analysis session ${rcaCase.caseName}",
            text = """
                |Hi,
                |
                |$inviterName has invited you to a Root Cause Analysis session ${rcaCase.caseName}.
                |Click here to participate in the session: ${invitationLink(invitation, rcaCase)}
                |
                |If you don't know the inviter or you have no idea of what this email is all about, you can just ignore this email.
                |
                |Please note: ARCA-tool will never request your login information through email.
                |
                |Best regards,
                |The ARCA-tool Team
            """.trimMargin(),
        )
    }

    fun invitationLink(invitation: Invitation, rcaCase: RcaCase): String {
        val token = UriUtils.encodePathSegment(InvitationToken.create(invitation.hash), StandardCharsets.UTF_8)
        return "${baseUrl.trimEnd('/')}/invitations/${invitation.id}/${rcaCase.id}/$token"
    }
}
