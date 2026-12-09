package com.carped.inventario.dto;

import com.carped.inventario.model.EstadoHerramienta;
import jakarta.validation.constraints.NotNull;

public record EstadoRequest(@NotNull EstadoHerramienta estado) {}
