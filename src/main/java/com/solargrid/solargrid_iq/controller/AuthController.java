package com.solargrid.solargrid_iq.controller;

import com.solargrid.solargrid_iq.service.AccountService;
import com.solargrid.solargrid_iq.service.AccountService.UsernameAlreadyExistsException;
import com.solargrid.solargrid_iq.security.AppUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AuthController {
    private final AccountService accountService;

    public AuthController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/restricted")
    public String restricted(
            @AuthenticationPrincipal AppUserPrincipal principal,
            Model model) {
        model.addAttribute("username", principal.getUsername());
        return "restricted";
    }

    @GetMapping("/register")
    public String register() {
        return "register";
    }

    @PostMapping("/register")
    public String createAccount(
            @RequestParam String username,
            @RequestParam String password,
            @RequestParam String confirmPassword,
            Model model) {
        if (!password.equals(confirmPassword)) {
            model.addAttribute("registrationError", "Passwords do not match.");
            model.addAttribute("submittedUsername", username);
            return "register";
        }

        try {
            accountService.registerUser(username, password);
        } catch (UsernameAlreadyExistsException exception) {
            model.addAttribute("registrationError", "That username is already registered.");
            model.addAttribute("submittedUsername", username);
            return "register";
        } catch (IllegalArgumentException exception) {
            model.addAttribute("registrationError", exception.getMessage());
            model.addAttribute("submittedUsername", username);
            return "register";
        }
        return "redirect:/login?registered";
    }
}
