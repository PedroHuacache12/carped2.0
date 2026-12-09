package com.carped.inventory.quality.service;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.quality.dto.Requests.*;
import com.carped.inventory.quality.dto.Responses.*;

/** Incidentes (daño/pérdida), su evaluación, inspecciones sueltas y la baja de herramientas. */
public interface IncidentService {
    PageResponse<IncidentResponse> list(String status, String type, Long assetId, int page, int size);
    IncidentResponse get(Long id);
    IncidentResponse report(IncidentReport req);
    IncidentResponse evaluate(Long id, Evaluate req);
    void retire(Long assetId, Retire req);
    PageResponse<InspectionResponse> inspections(Long assetId, int page, int size);
    InspectionResponse inspect(InspectionRequest req);
}
