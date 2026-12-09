package com.carped.inventory.project.dto;

import com.carped.inventory.project.model.WorkStatus;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class Responses {
    private Responses() {}

    public record ProjectResponse(Long id, String code, String name, String client, String address, Long managerId, String managerName,
                                  LocalDate startsOn, LocalDate endsOn, WorkStatus status, String notes, long openWorkOrders) {}

    public record TeamMember(Long id, String code, String fullName) {}

    public record ToolRequestResponse(Long id, Long workOrderId, Long assetId, String assetCode, String assetName, Long categoryId,
                                      String categoryName, int quantity, String status) {}

    /** team/requests solo vienen completos en el detalle; openCustodies = herramientas aún en manos del equipo para este trabajo. */
    public record WorkOrderResponse(Long id, String code, Long projectId, String projectName, String name, String description,
                                    LocalDate scheduledFor, OffsetDateTime startedAt, OffsetDateTime finishedAt, Long leadId, String leadName,
                                    WorkStatus status, String notes, List<TeamMember> team, List<ToolRequestResponse> requests, long openCustodies) {}
}
