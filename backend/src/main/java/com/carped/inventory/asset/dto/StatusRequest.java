package com.carped.inventory.asset.dto;

import com.carped.inventory.asset.model.AssetStatus;
import jakarta.validation.constraints.*;

public record StatusRequest(@NotNull AssetStatus status, @Size(max = 500) String notes) {}
