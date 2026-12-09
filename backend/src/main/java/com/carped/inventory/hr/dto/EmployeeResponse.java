package com.carped.inventory.hr.dto;

import com.carped.inventory.hr.model.EmployeeStatus;
import java.time.LocalDate;

public record EmployeeResponse(Long id, String code, String fullName, String documentNumber, String jobTitle, String area,
                               String phone, EmployeeStatus status, LocalDate hiredOn, LocalDate leftOn, String notes) {}
