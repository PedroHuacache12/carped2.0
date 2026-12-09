package com.carped.inventory.project.dto;

import com.carped.inventory.project.model.WorkStatus;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.List;

public final class Requests {
    private Requests() {}

    public record ProjectRequest(@NotBlank @Size(max = 150) String name, @Size(max = 150) String client, @Size(max = 250) String address,
                                 Long managerId, LocalDate startsOn, LocalDate endsOn, @Size(max = 500) String notes) {}

    public record WorkOrderRequest(@NotNull Long projectId, @NotBlank @Size(max = 150) String name, @Size(max = 500) String description,
                                   LocalDate scheduledFor, Long leadId, @Size(max = 500) String notes) {}

    public record StatusRequest(@NotNull WorkStatus status) {}

    public record TeamRequest(@NotNull @Size(max = 100) List<Long> employeeIds) {}

    /** Se pide una herramienta concreta (assetId) o, si no importa cuál, N de una categoría. */
    public record ToolRequestCreate(Long assetId, Long categoryId, @Min(1) @Max(50) Integer quantity) {}
}
