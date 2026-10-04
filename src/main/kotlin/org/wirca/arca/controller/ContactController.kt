package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
class ContactController {

    @GetMapping("/contact", "/ContactController/index")
    fun index(request: HttpServletRequest): String {
        request.getSession(false)?.setAttribute("activePage", "contact")
        return "ContactController/index"
    }
}
