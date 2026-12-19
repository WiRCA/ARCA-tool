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

import jakarta.servlet.DispatcherType
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.AnyRequestMatcher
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
                // The error page of a request that has already been refused or has failed, shown with its own status
                requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()

                // The forms that create and change cases. These must come before the public case pages below.
                requests.requestMatchers("/cases", "/cases/new", "/cases/*/edit").authenticated()
                requests.requestMatchers(HttpMethod.POST, "/cases", "/cases/*").authenticated()

                requests.requestMatchers(
                    "/",
                    "/register",
                    "/invitations/**",
                    "/password/forgot",
                    "/password/reset/**",
                    "/about",
                    "/contact",
                    "/help",
                    "/app/**",
                    "/stylesheets/**",
                    "/javascripts/**",
                    "/images/**",
                    "/documents/**",
                    "/public/**",
                    "/actuator/health",
                    // Swagger UI and the spec, which are served only in the dev and acceptance profiles
                    "/swagger-ui/**",
                    "/openapi/**",
                    "/webjars/**",
                ).permitAll()

                // Public cases can be read and edited without an account. Each of these controllers checks access
                // to the case itself.
                requests.requestMatchers(
                    "/cases/*",
                    "/cases/*/table",
                    "/cases/*/dimensions",
                    "/cases/*/export.csv",
                    "/causes/*/corrections",
                    "/monitoring",
                    "/monitoring/**",
                    "/api/cases/*/events",
                    "/api/causes/**",
                    "/api/monitoring/**",
                ).permitAll()

                requests.anyRequest().authenticated()
            }
            // The JSON API answers 401; everything else sends the visitor to the login on the front page.
            .exceptionHandling { exceptions ->
                exceptions.defaultAuthenticationEntryPointFor(
                    HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    PathPatternRequestMatcher.withDefaults().matcher("/api/**"),
                )
                exceptions.defaultAuthenticationEntryPointFor(LoginUrlAuthenticationEntryPoint("/"), AnyRequestMatcher.INSTANCE)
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
