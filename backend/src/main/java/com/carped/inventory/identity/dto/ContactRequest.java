package com.carped.inventory.identity.dto;

import jakarta.validation.constraints.*;

public record ContactRequest(@Pattern(regexp = "[0-9]{9}", message = "El celular debe tener 9 dígitos") String phone, @Size(max = 200) String address) {}
