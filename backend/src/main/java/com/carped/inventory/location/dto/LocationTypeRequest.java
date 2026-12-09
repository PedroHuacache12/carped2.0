package com.carped.inventory.location.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record LocationTypeRequest(@NotBlank @Pattern(regexp = "[A-Z0-9_]{2,30}", message = "use MAYÚSCULAS, números o _") String code, @NotBlank String name) {}
