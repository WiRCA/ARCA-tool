package org.wirca.arca.user

import jakarta.servlet.http.HttpServletRequest
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PostMapping

@Controller
class RegisterController(
    private val userRepository: UserRepository,
) {

    @GetMapping("/register")
    fun showRegisterForm(request: HttpServletRequest, model: Model): String {
        request.getSession(false)?.setAttribute("activePage", "index")
        model.addAttribute("form", UserRegistrationForm())
        return "RegisterController/registerUser"
    }

    @PostMapping("/register")
    fun register(
        @ModelAttribute("form") form: UserRegistrationForm,
        model: Model,
    ): String {
        val trimmedEmail = form.email.trim()
        val trimmedName = form.name.trim()
        val password = form.password
        val passwordConfirmation = form.passwordConfirmation

        when {
            trimmedEmail.isBlank() -> {
                model.addAttribute("error", "Email is required.")
                return "RegisterController/registerUser"
            }
            userRepository.findByEmail(trimmedEmail).isPresent -> {
                model.addAttribute("error", "A user with this email already exists.")
                return "RegisterController/registerUser"
            }
            password.isBlank() -> {
                model.addAttribute("error", "Password is required.")
                return "RegisterController/registerUser"
            }
            password != passwordConfirmation -> {
                model.addAttribute("error", "Passwords do not match.")
                return "RegisterController/registerUser"
            }
        }

        val user = User(
            email = trimmedEmail,
            name = trimmedName.ifBlank { trimmedEmail.substringBefore('@').ifBlank { trimmedEmail } },
            password = password,
            caseIds = sortedSetOf()
        )
        userRepository.save(user)
        model.addAttribute("success", "Registration successful. Please sign in.")
        return "RegisterController/registerUser"
    }
}
