package org.wirca.arca.controller

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping

class LegacyRouteCompatibilityTest {
    @Test
    fun `legacy RCA case creation route supports get and post`() {
        val controller = LegacyRcaCaseCreationController::class.java
        val getPath = controller.getMethod(
            "createForm",
            jakarta.servlet.http.HttpServletRequest::class.java,
            org.springframework.ui.Model::class.java,
        ).getAnnotation(GetMapping::class.java).value
        val postPath = controller.getMethod(
            "create",
            org.wirca.arca.rca.RcaCaseForm::class.java,
            org.springframework.ui.Model::class.java,
        ).getAnnotation(PostMapping::class.java).value

        assertTrue(getPath.contains("/CreateRCACase"))
        assertTrue(postPath.contains("/CreateRCACase"))
    }
}
