package com.carped.inventory.location.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** El código interno se genera a partir del nombre: nadie tiene que inventarlo. */
public record LocationTypeRequest(@NotBlank @Size(max = 80) String name) {}
