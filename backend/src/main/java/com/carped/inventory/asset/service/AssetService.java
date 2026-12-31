package com.carped.inventory.asset.service;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.common.web.PageResponse;
import java.util.List;
import java.util.UUID;

public interface AssetService {
    PageResponse<AssetResponse> search(String q, Long categoryId, Long locationId, String status, int page, int size);
    AssetResponse get(Long id);
    AssetResponse getByPublicId(UUID publicId);
    AssetResponse create(AssetRequest request);
    /** Crea N unidades iguales en una sola transacción (todo o nada). */
    List<AssetResponse> createBatch(BatchRequest request);
    AssetResponse update(Long id, AssetRequest request);
    /** Mueve varias herramientas a una ubicación: todo o nada, un movimiento por herramienta. */
    List<AssetResponse> move(MoveRequest request);
    AssetResponse changeStatus(Long id, StatusRequest request);
    List<TimelineEntry> timeline(Long id);
}
