package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

class IndexPageControllerTest {
    @AfterEach
    fun clearContext() = SecurityContextHolder.clearContext()

    @Test
    fun `signed in root request redirects to user home`() {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(
                "user@example.com",
                null,
                listOf(org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER")),
            )

        assertEquals("redirect:/user", IndexPageController().index(mock(HttpServletRequest::class.java)))
    }

    @Test
    fun `anonymous root request renders public landing page`() {
        SecurityContextHolder.clearContext()

        assertEquals("IndexPageController/index", IndexPageController().index(MockHttpServletRequest()))
    }

    @Test
    fun `favicon request returns the legacy unconditional not found response`() {
        val mvc = MockMvcBuilders.standaloneSetup(IndexPageController()).build()

        mvc.perform(get("/favicon.ico"))
            .andExpect(status().isNotFound)
            .andExpect(content().string(""))
    }
}
