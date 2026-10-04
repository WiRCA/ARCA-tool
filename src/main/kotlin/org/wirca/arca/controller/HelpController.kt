package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
class HelpController {

    @GetMapping("/help", "/HelpController/index")
    fun index(request: HttpServletRequest): String {
        request.getSession(false)?.setAttribute("activePage", "help")
        return "HelpController/index"
    }
}
