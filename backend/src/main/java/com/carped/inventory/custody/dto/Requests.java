package com.carped.inventory.custody.dto;

import com.carped.inventory.custody.model.Enums.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;

/** Contratos de entrada de las operaciones de custodia. Todas agrupan N herramientas en un solo comprobante. */
public final class Requests {
    private Requests() {}

    /** confirmNow (por defecto true): el almacenero registra "recibido conforme" en nombre del trabajador (D-2). */
    public record Delivery(@NotNull Long employeeId, @NotNull CustodyKind kind, Long workOrderId, @Size(max = 250) String noWorkReason,
                           OffsetDateTime expectedReturnAt, @NotEmpty @Size(max = 100) List<Long> assetIds, Long destinationLocationId,
                           Boolean confirmNow, AcceptedMethod acceptedMethod, @Size(max = 500) String notes) {}

    public record Confirm(AcceptedMethod acceptedMethod) {}

    public record ReturnItem(@NotNull Long assetId, String physicalCondition, @Size(max = 500) String notes) {}

    /** returnedByEmployeeId opcional: si no viene se asume el custodio vigente de cada herramienta. */
    public record Return(@NotEmpty @Size(max = 100) List<@Valid ReturnItem> items, @NotNull Long destinationLocationId,
                         Long returnedByEmployeeId, @Size(max = 500) String notes) {}

    public record CustodyTransfer(@NotEmpty @Size(max = 100) List<Long> assetIds, @NotNull Long toEmployeeId, Long fromEmployeeId,
                                  @NotBlank @Size(max = 250) String reason, AcceptedMethod acceptedMethod) {}

    public record LocationTransfer(@NotEmpty @Size(max = 100) List<Long> assetIds, @NotNull Long toLocationId, TransferMode mode,
                                   @Size(max = 500) String notes) {}

    public record Reverse(@NotBlank @Size(max = 250) String reason) {}
}
