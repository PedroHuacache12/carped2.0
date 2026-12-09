package com.carped.inventory.quality.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class Responses {
    private Responses() {}

    public record IncidentResponse(Long id, Long assetId, String assetCode, String assetName, String type, String status, String description,
                                   String reportedBy, OffsetDateTime reportedAt, String employeeName, String decision, String resolution, OffsetDateTime resolvedAt) {}

    public record InspectionResponse(Long id, Long assetId, String assetCode, String assetName, Long incidentId, String inspectedBy,
                                     OffsetDateTime inspectedAt, String result, String conditionFound, String notes) {}

    public record MaintenanceResponse(Long id, Long assetId, String assetCode, String assetName, Long incidentId, String kind, String status,
                                      String description, String vendor, OffsetDateTime startedAt, OffsetDateTime finishedAt, BigDecimal cost, String resultCondition) {}
}
