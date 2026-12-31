package com.carped.inventory.location.dto;

import jakarta.validation.constraints.*;

/** Lugar de un rack en el plano 3D, en metros; rotY en grados. */
public record LayoutRequest(@NotNull @DecimalMin("-5000") @DecimalMax("5000") Double x, @NotNull @DecimalMin("-5000") @DecimalMax("5000") Double z,
                            @NotNull @DecimalMin("-360") @DecimalMax("360") Double rotY) {}
