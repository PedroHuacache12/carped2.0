package com.carped.inventory.hr.controller;

import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.hr.dto.*;
import com.carped.inventory.hr.model.EmployeeStatus;
import com.carped.inventory.hr.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/employees") @RequiredArgsConstructor
public class EmployeeController {
    private final EmployeeService service;

    @GetMapping @PreAuthorize("hasAuthority('employee:read')")
    public PageResponse<EmployeeResponse> search(@RequestParam(required = false) String q, @RequestParam(required = false) EmployeeStatus status,
                                                 @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.search(q, status, page, size);
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('employee:read')")
    public EmployeeResponse get(@PathVariable Long id) { return service.get(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('employee:write')")
    public EmployeeResponse create(@Valid @RequestBody EmployeeRequest req) { return service.create(req); }

    @PutMapping("/{id}") @PreAuthorize("hasAuthority('employee:write')")
    public EmployeeResponse update(@PathVariable Long id, @Valid @RequestBody EmployeeRequest req) { return service.update(id, req); }

    @PutMapping("/{id}/status") @PreAuthorize("hasAuthority('employee:write')")
    public EmployeeResponse status(@PathVariable Long id, @Valid @RequestBody EmployeeStatusRequest req) { return service.changeStatus(id, req); }
}
