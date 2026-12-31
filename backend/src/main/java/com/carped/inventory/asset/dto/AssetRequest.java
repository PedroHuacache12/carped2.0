package com.carped.inventory.asset.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

/** locationId solo se usa al crear; después la ubicación cambia con "mover" y el estado con "cambiar estado" (ambos quedan en el historial). */
public record AssetRequest(@NotBlank @Size(max = 150) String name, @Size(max = 500) String description, @NotNull Long categoryId,
                           @Size(max = 100) String brand, @Size(max = 100) String model, @Size(max = 100) String serialNumber,
                           LocalDate acquiredOn, @Size(max = 150) String supplier, @PositiveOrZero BigDecimal acquisitionCost,
                           @Size(max = 500) String notes, Long locationId) {}
