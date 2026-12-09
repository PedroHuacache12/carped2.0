package com.carped.inventario.service;

import com.carped.inventario.dto.*;
import java.util.List;

public interface UbicacionService {
    List<UbicacionResponse> listar();
    UbicacionResponse crear(UbicacionRequest req);
    UbicacionResponse actualizar(Long id, UbicacionRequest req);
    void eliminar(Long id);
}
