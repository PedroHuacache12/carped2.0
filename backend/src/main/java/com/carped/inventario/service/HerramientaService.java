package com.carped.inventario.service;

import com.carped.inventario.dto.*;
import com.carped.inventario.model.EstadoHerramienta;
import java.util.List;

public interface HerramientaService {
    List<HerramientaResponse> listar(EstadoHerramienta estado, String q, Long personaId);
    HerramientaResponse obtener(Long id);
    HerramientaResponse crear(HerramientaRequest req);
    HerramientaResponse actualizar(Long id, HerramientaRequest req);
    HerramientaResponse cambiarEstado(Long id, EstadoRequest req);
    void eliminar(Long id);
    List<MovimientoResponse> historial(Long id);
}
