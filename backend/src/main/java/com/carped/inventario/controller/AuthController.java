package com.carped.inventario.controller;

import com.carped.inventario.dto.*;
import com.carped.inventario.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/auth") @RequiredArgsConstructor
public class AuthController {
    private final AuthService service;

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest req) { return service.login(req); }
}
