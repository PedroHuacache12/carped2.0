package com.carped.inventario.dto;

import com.carped.inventario.model.Condicion;
import com.carped.inventario.model.TipoMovimiento;
import java.time.LocalDateTime;

public record MovimientoResponse(Long id, Long herramientaId, String herramienta, String persona, String ubicacion,
                                 TipoMovimiento tipo, Condicion condicion, String nota,
                                 LocalDateTime fechaHora, String registradoPor) {}
