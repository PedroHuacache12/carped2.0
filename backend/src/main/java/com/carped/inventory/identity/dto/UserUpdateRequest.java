package com.carped.inventory.identity.dto;

import jakarta.validation.constraints.*;
import java.util.Set;

/** password es opcional: si viene, se restablece la contraseña y se cierran todas las sesiones. */
public record UserUpdateRequest(boolean active, @NotEmpty Set<String> roles, Long employeeId,
                                @Size(min = 10, max = 72) String password) {}
