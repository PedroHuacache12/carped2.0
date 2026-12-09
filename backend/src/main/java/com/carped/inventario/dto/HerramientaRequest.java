package com.carped.inventario.dto;

import jakarta.validation.constraints.NotBlank;

public record HerramientaRequest(@NotBlank String codigo, @NotBlank String nombre, String marca, String serie) {}
