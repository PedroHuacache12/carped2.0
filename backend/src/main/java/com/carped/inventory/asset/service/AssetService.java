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
    AssetResponse update(Long id, AssetRequest request);
    List<TimelineEntry> timeline(Long id);
}
