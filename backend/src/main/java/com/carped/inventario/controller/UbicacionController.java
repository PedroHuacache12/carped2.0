package com.carped.inventario.controller;

import com.carped.inventario.dto.*;
import com.carped.inventario.service.UbicacionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/ubicaciones") @RequiredArgsConstructor
public class UbicacionController {
    private final UbicacionService service;

    @GetMapping public List<UbicacionResponse> listar() { return service.listar(); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public UbicacionResponse crear(@Valid @RequestBody UbicacionRequest req) { return service.crear(req); }

    @PutMapping("/{id}")
    public UbicacionResponse actualizar(@PathVariable Long id, @Valid @RequestBody UbicacionRequest req) { return service.actualizar(id, req); }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) { service.eliminar(id); }
}
