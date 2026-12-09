package com.carped.inventory.identity.dto;

import java.util.List;

public record MeResponse(String email, List<String> roles, List<String> permissions, boolean mustChangePassword) {}
