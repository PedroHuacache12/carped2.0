package com.carped.inventory.asset.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record LabelRequest(@NotEmpty @Size(max = 500) List<Long> assetIds, @NotNull Long templateId, @Min(1) @Max(20) Integer copies) {}
