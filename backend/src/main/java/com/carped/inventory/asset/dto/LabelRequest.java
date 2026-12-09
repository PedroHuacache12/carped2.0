package com.carped.inventory.asset.dto;

import jakarta.validation.constraints.*;
import java.util.List;

public record LabelRequest(@NotEmpty @Size(max = 500) List<Long> assetIds, @NotNull Long templateId, @Min(1) @Max(20) Integer copies,
                           /** QR (por defecto), CODE128 (barras, para mangos angostos) o DATAMATRIX (muy compacto). */
                           @Pattern(regexp = "QR|CODE128|DATAMATRIX") String mark) {}
