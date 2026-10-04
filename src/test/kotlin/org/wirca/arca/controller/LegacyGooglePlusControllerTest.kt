package org.wirca.arca.controller

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping

class LegacyGooglePlusControllerTest {
    @Test
    fun `legacy Google Plus endpoint is explicitly retired`() {
        val mapping = LegacyGooglePlusController::class.java
            .getMethod("retiredGooglePlusSignIn")
            .getAnnotation(PostMapping::class.java)
        val response = LegacyGooglePlusController().retiredGooglePlusSignIn()

        assertEquals(listOf("/googleplus"), mapping.value.toList())
        assertEquals(HttpStatus.GONE, response.statusCode)
        assertEquals("retired", response.body?.get("status"))
    }
}
