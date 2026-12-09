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
    List<LocationTypeResponse> allTypes();
    LocationTypeResponse createType(LocationTypeRequest request);
    LocationTypeResponse renameType(Long id, LocationTypeRequest request);
    LocationTypeResponse setTypeActive(Long id, boolean active);
}
