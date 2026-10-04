package org.wirca.arca.controller

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.ResponseEntity
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
class IndexPageController {

	@GetMapping("/", "/IndexPageController/index")
	fun index(request: HttpServletRequest): String {
		request.getSession(false)?.setAttribute("activePage", "index")
		val authentication = SecurityContextHolder.getContext().authentication
		if (authentication != null && authentication.isAuthenticated && authentication.name != "anonymousUser") {
			return "redirect:/user"
		}
		return "IndexPageController/index"
	}

	@GetMapping("/favicon.ico")
	fun faviconNotFound(): ResponseEntity<Void> = ResponseEntity.notFound().build()
}
