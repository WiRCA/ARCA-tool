package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PostMapping
import org.wirca.arca.rca.RcaCaseController
import org.wirca.arca.rca.RcaCaseForm

@Controller
class LegacyRcaCaseCreationController(
    private val rcaCaseController: RcaCaseController,
) {
    @GetMapping("/CreateRCACase")
    fun createForm(request: HttpServletRequest, model: Model): String =
        rcaCaseController.newCase(request, model)

    @PostMapping("/CreateRCACase")
    fun create(
        @ModelAttribute("form") form: RcaCaseForm,
        model: Model,
    ): String = rcaCaseController.createCase(form, model)
}
