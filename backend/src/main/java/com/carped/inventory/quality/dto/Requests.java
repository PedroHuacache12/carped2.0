package com.carped.inventory.quality.dto;

import com.carped.inventory.asset.model.PhysicalCondition;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public final class Requests {
    private Requests() {}

    public record IncidentReport(@NotNull Long assetId, @NotNull @Pattern(regexp = "DANO|PERDIDA") String type, @NotBlank @Size(max = 500) String description) {}

    /** decision: DANO → APTO | MANTENIMIENTO | BAJA ; PERDIDA → HALLAZGO (exige locationId) | BAJA. */
    public record Evaluate(@NotNull @Pattern(regexp = "APTO|MANTENIMIENTO|BAJA|HALLAZGO") String decision, PhysicalCondition conditionFound,
                           @Size(max = 500) String notes, Long locationId) {}

    public record InspectionRequest(@NotNull Long assetId, @NotNull @Pattern(regexp = "APTO|REQUIERE_MANTENIMIENTO|NO_APTO") String result,
                                    @NotNull PhysicalCondition conditionFound, @Size(max = 500) String notes) {}

    public record Retire(@NotBlank @Size(max = 250) String reason) {}

    public record MaintenanceStart(@NotNull Long assetId, @NotNull @Pattern(regexp = "PREVENTIVO|CORRECTIVO") String kind,
                                   @NotBlank @Size(max = 500) String description, @Size(max = 150) String vendor) {}

    /** operational = vuelve a servicio con resultCondition; si no, queda fuera de servicio (no reparable). */
    public record MaintenanceFinish(boolean operational, PhysicalCondition resultCondition, @DecimalMin("0") BigDecimal cost, @Size(max = 500) String notes) {}
}
