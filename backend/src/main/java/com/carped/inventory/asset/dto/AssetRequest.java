package com.carped.inventory.asset.dto;

import com.carped.inventory.asset.model.PhysicalCondition;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/** locationId solo se usa al crear (ubicación inicial); después la ubicación cambia únicamente por traslados registrados. */
public record AssetRequest(@NotBlank @Size(max = 150) String name, @Size(max = 500) String description, @NotNull Long categoryId,
                           @Size(max = 100) String brand, @Size(max = 100) String model, @Size(max = 100) String serialNumber,
                           LocalDate acquiredOn, @Size(max = 150) String supplier, @PositiveOrZero BigDecimal acquisitionCost,
                           PhysicalCondition physicalCondition, @Size(max = 500) String notes, Long locationId) {}
