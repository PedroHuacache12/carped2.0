package com.carped.inventario.dto;

import com.carped.inventario.model.TipoUbicacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UbicacionRequest(@NotBlank String nombre, @NotNull TipoUbicacion tipo, String direccion) {}
