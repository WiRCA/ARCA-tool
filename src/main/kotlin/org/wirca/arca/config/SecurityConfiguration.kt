/*
 * Copyright (C) 2012 by Eero Laukkanen, Risto Virtanen, Jussi Patana, Juha Viljanen,
 * Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi, Mikko Valjus,
 * Timo Lehtinen, Jaakko Harjuhahto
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

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.core.userdetails.User
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.MessageDigestPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain
import org.wirca.arca.user.UserRepository

@Configuration
class SecurityConfiguration {

    @Bean
    fun passwordEncoder(): PasswordEncoder = MessageDigestPasswordEncoder("SHA-256")

    @Bean
    fun userDetailsService(userRepository: UserRepository): UserDetailsService =
        UserDetailsService { username ->
            val account = userRepository.findByEmail(username)
                .orElseThrow { UsernameNotFoundException("User not found: $username") }

            User.withUsername(account.email)
                .password(account.password)
                .authorities("ROLE_USER")
                .build()
        }

    @Bean
    fun securityFilterChain(http: HttpSecurity, userDetailsService: UserDetailsService): SecurityFilterChain =
        http
            .userDetailsService(userDetailsService)
            .authorizeHttpRequests { exchanges ->
                exchanges.requestMatchers(
                    "/",
                    "/register",
                    "/register/**",
                    "/googleplus",
                    "/about",
                    "/AboutController/index",
                    "/contact",
                    "/ContactController/index",
                    "/help",
                    "/HelpController/index",
                    "/monitoring",
                    "/MonitoringController/index",
                    "/MonitoringController/rcaCaseSelecting",
                    "/MonitoringController/dimensionDiagram",
                    "/MonitoringController/classificationTable",
                    "/MonitoringController/causesAndCorrections",
                    "/MonitoringController/changeCauseStatus",
                    "/MonitoringController/changeCorrectionStatus",
                    "/IndexPageController/index",
                    "/CauseController/nodeMoved",
                    "/CauseController/addRelation",
                    "/CauseController/deleteRelation",
                    "/CauseController/addCorrection",
                    "/CauseController/getCorrections",
                    "/CauseController/setClassifications",
                    "/stylesheets/**",
                    "/javascripts/**",
                    "/images/**",
                    "/public/**",
                    "/{urlHash}",
                    "/{urlHash}/**",
                ).permitAll()
                exchanges.anyRequest().authenticated()
            }
            .formLogin { loginConfigurer ->
                loginConfigurer
                    .loginPage("/")
                    .loginProcessingUrl("/login")
                    .successHandler(PrivateCaseLoginSuccessHandler())
            }
            .logout { logoutConfigurer ->
                logoutConfigurer
                    .logoutUrl("/logout")
                    .logoutSuccessUrl("/")
            }
            .csrf { }
            .build()
}