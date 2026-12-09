package com.carped.inventory.asset.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CategoryRequest(Long parentId, @NotBlank @Size(max = 100) String name) {}
