package com.jllado.weightcontrol.api;

import com.jllado.weightcontrol.api.dto.AuthDtos.AuthUserResponse;
import com.jllado.weightcontrol.api.dto.AuthDtos.GoogleLoginRequest;
import com.jllado.weightcontrol.domain.User;
import com.jllado.weightcontrol.security.AuthenticatedUser;
import com.jllado.weightcontrol.security.CurrentUserService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import com.jllado.weightcontrol.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final CurrentUserService currentUserService;

    public AuthController(AuthService authService, CurrentUserService currentUserService) {
        this.authService = authService;
        this.currentUserService = currentUserService;
    }

    @PostMapping("/google")
    public AuthUserResponse login(@Valid @RequestBody GoogleLoginRequest request, HttpServletRequest browser, HttpServletResponse response) {
        User user = authService.loginWithGoogle(request.credential(), request.language(), browser.getCookies(), response);
        return AuthUserResponse.from(user);
    }

    @GetMapping("/me")
    public AuthUserResponse me() {
        User user = currentUserService.requireUser();
        return AuthUserResponse.from(user);
    }

    @PostMapping("/logout")
    public void logout(@AuthenticationPrincipal AuthenticatedUser principal, HttpServletRequest browser, HttpServletResponse response) {
        authService.logout(principal, browser.getCookies(), response);
    }
}
