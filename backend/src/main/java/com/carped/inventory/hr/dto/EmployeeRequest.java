package com.carped.inventory.hr.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** documentNumber null = sin cambios (así un usuario sin permiso sobre el documento no lo pisa con el valor enmascarado). */
public record EmployeeRequest(@NotBlank @Size(max = 150) String fullName, @Size(max = 20) String documentNumber,
                              @Size(max = 100) String jobTitle, @Size(max = 100) String area, @Size(max = 30) String phone,
                              LocalDate hiredOn, @Size(max = 500) String notes) {}
