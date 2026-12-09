package com.carped.inventory.project.service;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.project.dto.Requests.*;
import com.carped.inventory.project.dto.Responses.*;
import com.carped.inventory.project.model.WorkStatus;

public interface WorkOrderService {
    PageResponse<WorkOrderResponse> search(Long projectId, String q, WorkStatus status, int page, int size);
    WorkOrderResponse get(Long id);
    WorkOrderResponse create(WorkOrderRequest req);
    WorkOrderResponse update(Long id, WorkOrderRequest req);
    WorkOrderResponse changeStatus(Long id, WorkStatus status);
    WorkOrderResponse setTeam(Long id, TeamRequest req);
    ToolRequestResponse addRequest(Long workOrderId, ToolRequestCreate req);
    /** action: approve | reject | cancel */
    ToolRequestResponse decide(Long requestId, String action);
}
