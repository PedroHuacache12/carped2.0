package com.carped.inventory.location.service;

import com.carped.inventory.location.dto.*;
import java.util.List;

public interface LocationService {
    List<LocationNode> tree();
    LocationNode create(LocationRequest request);
    LocationNode update(Long id, LocationUpdateRequest request);
    LocationNode move(Long id, LocationMoveRequest request);
    void deactivate(Long id);
    List<LocationTypeResponse> types();
    LocationTypeResponse createType(LocationTypeRequest request);
}
