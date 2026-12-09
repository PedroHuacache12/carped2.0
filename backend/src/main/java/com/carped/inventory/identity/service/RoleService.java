package com.carped.inventory.identity.service;

import com.carped.inventory.identity.dto.*;
import java.util.List;

public interface RoleService {
    List<PermissionResponse> permissions();
    RoleResponse create(RoleRequest request);
    RoleResponse update(Long id, RoleRequest request);
    void delete(Long id);
}
