package com.carped.inventory.location.service;

import com.carped.inventory.location.dto.*;
import java.util.List;

public interface LocationService {
    LocationDetail detail(Long id);
    LocationNode layout(Long id, LayoutRequest request);
    List<LocationNode> addLevels(Long id, LevelsRequest request);
    /** Lo leído en una etiqueta: el UUID del QR o el código corto (ALT1-E03). */
    LocationDetail lookup(String scanned);
    /** Ruta legible de varias ubicaciones, para las etiquetas. */
    java.util.List<LocationDetail> details(java.util.Collection<Long> ids);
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
