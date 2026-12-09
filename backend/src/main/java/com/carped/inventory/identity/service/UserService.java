package com.carped.inventory.identity.service;

import com.carped.inventory.identity.dto.*;
import java.util.List;

public interface UserService {
    List<UserResponse> list();
    UserResponse create(UserCreateRequest request);
    UserResponse update(Long id, UserUpdateRequest request);
    List<RoleResponse> roles();
}
