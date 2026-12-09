package com.carped.inventario.service;

import com.carped.inventario.dto.*;
import java.util.List;

public interface MovimientoService {
    MovimientoResponse registrar(MovimientoRequest req, String usuario);
    List<MovimientoResponse> recientes();
}
