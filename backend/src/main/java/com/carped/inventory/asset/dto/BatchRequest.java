package com.carped.inventory.asset.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/** Registro de varias unidades iguales: cada una recibe su propio código y QR. */
public record BatchRequest(@NotNull @Valid AssetRequest asset, @NotNull @Min(1) @Max(100) Integer quantity) {}
