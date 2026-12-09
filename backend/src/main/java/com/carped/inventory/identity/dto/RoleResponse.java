package com.carped.inventory.identity.dto;

import java.util.List;

public record RoleResponse(Long id, String code, String name, boolean system, long userCount, List<String> permissions) {}
