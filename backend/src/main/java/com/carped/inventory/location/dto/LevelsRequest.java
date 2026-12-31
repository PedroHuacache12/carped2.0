package com.carped.inventory.location.dto;

import jakarta.validation.constraints.*;

/** Cuántos niveles agregar a un estante (se numeran a continuación de los que ya tiene). */
public record LevelsRequest(@NotNull @Min(1) @Max(30) Integer count) {}
