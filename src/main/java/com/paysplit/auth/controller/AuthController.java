package com.paysplit.auth.controller;

import com.paysplit.auth.dto.LoginRequest;
import com.paysplit.auth.dto.RefreshRequest;
import com.paysplit.auth.dto.RegisterRequest;
import com.paysplit.auth.dto.TokenResponse;
import com.paysplit.auth.service.AuthService;
import com.paysplit.auth.service.RateLimiter;
import com.paysplit.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Authentication")
@SecurityRequirements // public endpoints: no bearer token
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;
    private final RateLimiter rateLimiter;

    public AuthController(AuthService auth, RateLimiter rateLimiter) {
        this.auth = auth;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account",
            description = "New accounts start with verificationStatus PENDING; an admin must verify them before income is accepted.")
    public UserResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        rateLimiter.check("register:" + http.getRemoteAddr());
        return UserResponse.from(auth.register(request));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in", description = "Returns a 15-minute access token and a single-use refresh token.")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        rateLimiter.check("login:" + http.getRemoteAddr());
        return auth.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate tokens",
            description = "Consumes the refresh token and returns a new pair. Re-using a consumed token revokes the whole session family.")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request, HttpServletRequest http) {
        rateLimiter.check("refresh:" + http.getRemoteAddr());
        return auth.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Log out", description = "Revokes the refresh token's session family. Always returns 204.")
    public void logout(@Valid @RequestBody RefreshRequest request) {
        auth.logout(request.refreshToken());
    }
}
