package com.carped.inventario.dto;

import com.carped.inventario.model.TipoUbicacion;

public record UbicacionResponse(Long id, String nombre, TipoUbicacion tipo, String direccion) {}
