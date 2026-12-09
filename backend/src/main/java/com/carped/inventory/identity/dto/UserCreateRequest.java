package com.carped.inventory.identity.dto;

import jakarta.validation.constraints.*;
import java.util.Set;

public record UserCreateRequest(@NotBlank @Email String email, @NotBlank @Size(min = 10, max = 72) String password,
                                @NotEmpty Set<String> roles, Long employeeId) {}
