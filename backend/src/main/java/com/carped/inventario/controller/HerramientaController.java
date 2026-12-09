package com.carped.inventario.controller;

import com.carped.inventario.dto.*;
import com.carped.inventario.model.EstadoHerramienta;
import com.carped.inventario.service.HerramientaService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/herramientas") @RequiredArgsConstructor
public class HerramientaController {
    private final HerramientaService service;

    @GetMapping
    public List<HerramientaResponse> listar(@RequestParam(required = false) EstadoHerramienta estado,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(required = false) Long personaId) {
        return service.listar(estado, q, personaId);
    }

    @GetMapping("/{id}") public HerramientaResponse obtener(@PathVariable Long id) { return service.obtener(id); }

    @GetMapping("/{id}/historial") public List<MovimientoResponse> historial(@PathVariable Long id) { return service.historial(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public HerramientaResponse crear(@Valid @RequestBody HerramientaRequest req) { return service.crear(req); }

    @PutMapping("/{id}")
    public HerramientaResponse actualizar(@PathVariable Long id, @Valid @RequestBody HerramientaRequest req) { return service.actualizar(id, req); }

    @PutMapping("/{id}/estado")
    public HerramientaResponse estado(@PathVariable Long id, @Valid @RequestBody EstadoRequest req) { return service.cambiarEstado(id, req); }

    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) { service.eliminar(id); }
}
