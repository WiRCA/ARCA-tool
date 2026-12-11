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

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain
import org.wirca.arca.user.AccountUserDetailsService
import org.wirca.arca.user.LegacyAwarePasswordEncoder
import org.wirca.arca.user.PrivateCaseLoginSuccessHandler

@Configuration
class SecurityConfiguration {

    @Bean
    fun passwordEncoder(): PasswordEncoder = LegacyAwarePasswordEncoder

    @Bean
    fun securityFilterChain(http: HttpSecurity, userDetailsService: AccountUserDetailsService): SecurityFilterChain =
        http
            .userDetailsService(userDetailsService)
            .authorizeHttpRequests { requests ->
                // These share the single-segment shape of the public /{urlHash} route, so they must come first.
                requests.requestMatchers(
                    "/user",
                    "/UserController/**",
                    "/rcacases",
                    "/rcacases/**",
                    "/CreateRCACase",
                ).authenticated()

                requests.requestMatchers(
                    "/",
                    "/IndexPageController/index",
                    "/register",
                    "/register/**",
                    "/invitation/**",
                    "/password/forgot",
                    "/password/reset/**",
                    "/about",
                    "/AboutController/index",
                    "/contact",
                    "/ContactController/index",
                    "/help",
                    "/HelpController/index",
                    "/stylesheets/**",
                    "/javascripts/**",
                    "/images/**",
                    "/documents/**",
                    "/public/**",
                    "/actuator/health",
                ).permitAll()

                // Public cases can be read and edited without an account. Each of these controllers checks access
                // to the case itself.
                requests.requestMatchers(
                    "/monitoring",
                    "/monitoring/**",
                    "/MonitoringController/**",
                    "/CauseController/**",
                    "/{urlHash}",
                    "/{urlHash}/update/{lastReceived}",
                    "/{urlHash}/csv",
                    "/{urlHash}/table",
                    "/{urlHash}/dimensions",
                ).permitAll()

                requests.anyRequest().authenticated()
            }
            .formLogin { login ->
                login
                    .loginPage("/")
                    .loginProcessingUrl("/login")
                    .failureUrl("/?error")
                    .successHandler(PrivateCaseLoginSuccessHandler())
            }
            .logout { logout ->
                logout
                    .logoutUrl("/logout")
                    .logoutSuccessUrl("/?logout")
            }
            .csrf { }
            .build()
}
