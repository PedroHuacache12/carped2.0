package com.carped.inventory.identity.controller;

import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/auth") @RequiredArgsConstructor
public class AuthController {
    private final AuthService service;

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) { return service.login(req, http.getRemoteAddr()); }

    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest req) { return service.refresh(req.refreshToken()); }

    @PostMapping("/logout") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest req) { service.logout(req.refreshToken()); }

    @PostMapping("/change-password")
    public TokenResponse changePassword(@Valid @RequestBody ChangePasswordRequest req, Authentication auth) { return service.changePassword(auth.getName(), req); }

    @PutMapping("/me")
    public MeResponse updateMe(@Valid @RequestBody ContactRequest req, Authentication auth) { return service.updateContact(auth.getName(), req); }

    @GetMapping("/me")
    public MeResponse me(Authentication auth) { return service.me(auth.getName()); }
}
