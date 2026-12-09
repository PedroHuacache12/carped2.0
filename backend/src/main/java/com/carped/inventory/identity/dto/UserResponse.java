package com.carped.inventory.identity.dto;

import java.util.List;

public record UserResponse(Long id, String email, boolean active, Long employeeId, List<String> roles,
                           String fullName, String firstName, String paternalSurname, String maternalSurname,
                           String sex, String documentType, String documentNumber, String phone, String address) {}
