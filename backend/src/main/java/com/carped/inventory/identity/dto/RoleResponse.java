package com.carped.inventory.identity.dto;

import java.util.List;

public record RoleResponse(String code, String name, List<String> permissions) {}
