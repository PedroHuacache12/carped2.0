package com.carped.inventario.controller;

import com.carped.inventario.dto.*;
import com.carped.inventario.service.MovimientoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/movimientos") @RequiredArgsConstructor
public class MovimientoController {
    private final MovimientoService service;

    @GetMapping public List<MovimientoResponse> recientes() { return service.recientes(); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public MovimientoResponse registrar(@Valid @RequestBody MovimientoRequest req, Authentication auth) {
        return service.registrar(req, auth.getName());
    }
}
