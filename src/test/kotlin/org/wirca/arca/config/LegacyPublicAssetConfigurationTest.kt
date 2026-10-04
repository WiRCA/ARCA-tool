package org.wirca.arca.config

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import org.springframework.mock.web.MockServletContext
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext
import org.springframework.web.servlet.config.annotation.EnableWebMvc

class LegacyPublicAssetConfigurationTest {
    @Test
    fun `legacy public asset URL serves the same classpath file`() {
        val context = AnnotationConfigWebApplicationContext().apply {
            servletContext = MockServletContext()
            register(TestWebConfiguration::class.java)
            refresh()
        }

        try {
            val result = MockMvcBuilders.webAppContextSetup(context)
                .build()
                .perform(get("/public/stylesheets/main.css"))
                .andExpect(status().isOk)
                .andExpect(content().contentTypeCompatibleWith("text/css"))
                .andReturn()

            assertTrue(result.response.contentAsString.isNotBlank())
        } finally {
            context.close()
        }
    }

    @Configuration
    @EnableWebMvc
    @Import(LegacyPublicAssetConfiguration::class)
    class TestWebConfiguration
}
