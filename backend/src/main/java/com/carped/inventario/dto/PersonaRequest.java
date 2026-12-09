package com.carped.inventario.dto;

import jakarta.validation.constraints.NotBlank;

public record PersonaRequest(@NotBlank String nombre, String dni, String telefono) {}
