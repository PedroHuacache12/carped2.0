package com.carped.inventory.identity.dto;

import jakarta.validation.constraints.*;
import java.util.Set;

public record RoleRequest(@NotBlank @Size(max = 80) String name, @NotEmpty Set<String> permissions) {}
