package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.util.MultiValueMap
import org.wirca.arca.rca.RcaCaseController

@Controller
class LegacyRcaCaseCreationController(
    private val rcaCaseController: RcaCaseController,
) {
    @GetMapping("/CreateRCACase")
    fun createForm(request: HttpServletRequest, model: Model): String =
        rcaCaseController.newCase(request, model)

    @PostMapping("/CreateRCACase")
    fun create(
        @RequestParam parameters: MultiValueMap<String, String>,
        model: Model,
    ): String = rcaCaseController.createCase(LegacyRcaCaseFormAdapter.toForm(parameters), model)
}
