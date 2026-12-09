package com.carped.inventory.custody.dto;

import java.time.OffsetDateTime;
import java.util.List;

public final class Responses {
    private Responses() {}

    public record Line(Long movementId, Long assetId, String assetCode, String assetName, String movementType, String employee,
                       String fromLocation, String toLocation, String conditionAfter, Long reversesMovementId) {}

    /** replayed = true cuando es el resultado de una petición ya procesada (mismo Idempotency-Key). */
    public record Operation(Long id, String number, String type, String status, OffsetDateTime createdAt, String createdBy, String notes,
                            String employee, List<Line> lines, boolean replayed) {
        public Operation withReplayed(boolean r) { return new Operation(id, number, type, status, createdAt, createdBy, notes, employee, lines, r); }
    }

    public record OperationSummary(Long id, String number, String type, String status, OffsetDateTime createdAt, String createdBy,
                                   String employee, int assetCount) {}

    public record Custody(Long id, Long assetId, String assetCode, String assetName, Long employeeId, String employeeName, String kind,
                          String status, OffsetDateTime deliveredAt, OffsetDateTime acceptedAt, OffsetDateTime expectedReturnAt,
                          boolean overdue, String documentNumber) {}
}
