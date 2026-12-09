package com.carped.inventory.quality.service;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.quality.dto.Requests.*;
import com.carped.inventory.quality.dto.Responses.MaintenanceResponse;

public interface MaintenanceService {
    PageResponse<MaintenanceResponse> list(String status, Long assetId, int page, int size);
    MaintenanceResponse start(MaintenanceStart req);
    MaintenanceResponse finish(Long id, MaintenanceFinish req);
    MaintenanceResponse cancel(Long id);
}
