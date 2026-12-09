package com.carped.inventory.location.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LocationRequest(Long parentId, @NotNull Long typeId, @Size(max = 40) String code, @NotBlank @Size(max = 120) String name) {}
