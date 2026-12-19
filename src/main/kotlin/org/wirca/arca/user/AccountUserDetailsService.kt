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

import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsPasswordService
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Loads accounts by email and persists password hashes upgraded by Spring Security at login. */
@Service
class AccountUserDetailsService(
    private val userRepository: UserRepository,
) : UserDetailsService, UserDetailsPasswordService {

    override fun loadUserByUsername(username: String): UserDetails {
        val account = userRepository.findByEmail(username)
            .orElseThrow { UsernameNotFoundException("User not found") }
        return userDetails(account.email, account.password)
    }

    /** In one transaction, so that only the password is saved and not the cases of the user as they were loaded. */
    @Transactional(transactionManager = "userTransactionManager")
    override fun updatePassword(user: UserDetails, newPassword: String?): UserDetails {
        val account = userRepository.findByEmail(user.username).orElse(null)
        if (account == null || newPassword == null) return user
        account.password = newPassword
        userRepository.save(account)
        return userDetails(account.email, newPassword)
    }

    private fun userDetails(email: String, password: String): UserDetails =
        User.withUsername(email).password(password).authorities("ROLE_USER").build()
}
