package com.carped.inventory.asset.dto;

import jakarta.validation.constraints.*;
import java.util.List;

/** Mover varias herramientas a una ubicación de una sola vez. */
public record MoveRequest(@NotEmpty @Size(max = 500) List<Long> assetIds, @NotNull Long toLocationId, @Size(max = 500) String notes) {}
