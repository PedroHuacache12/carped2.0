package com.carped.inventario.dto;

import com.carped.inventario.model.Condicion;
import com.carped.inventario.model.TipoMovimiento;
import jakarta.validation.constraints.NotNull;

/** condicion es opcional: si no viene se asume BUENA. */
public record MovimientoRequest(@NotNull Long herramientaId, @NotNull Long personaId, @NotNull Long ubicacionId,
                                @NotNull TipoMovimiento tipo, Condicion condicion, String nota) {}
