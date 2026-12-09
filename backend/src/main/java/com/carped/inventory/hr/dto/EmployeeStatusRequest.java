package com.carped.inventory.hr.dto;

import com.carped.inventory.hr.model.EmployeeStatus;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record EmployeeStatusRequest(@NotNull EmployeeStatus status, LocalDate leftOn) {}
