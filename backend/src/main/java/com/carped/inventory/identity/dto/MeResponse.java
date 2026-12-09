package com.carped.inventory.identity.dto;

import java.util.List;

public record MeResponse(String email, String username, String fullName, String documentType, String documentNumber, String phone, String address, List<String> roles, List<String> permissions, boolean mustChangePassword) {}
