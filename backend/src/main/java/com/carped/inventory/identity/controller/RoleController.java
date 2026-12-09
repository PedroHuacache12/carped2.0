package com.carped.inventory.identity.controller;

import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.service.RoleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class RoleController {
    private final RoleService service;

    @GetMapping("/permissions") @PreAuthorize("hasAnyAuthority('user:manage','role:manage')")
    public List<PermissionResponse> permissions() { return service.permissions(); }

    @PostMapping("/roles") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('role:manage')")
    public RoleResponse create(@Valid @RequestBody RoleRequest req) { return service.create(req); }

    @PutMapping("/roles/{id}") @PreAuthorize("hasAuthority('role:manage')")
    public RoleResponse update(@PathVariable Long id, @Valid @RequestBody RoleRequest req) { return service.update(id, req); }

    @DeleteMapping("/roles/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('role:manage')")
    public void delete(@PathVariable Long id) { service.delete(id); }
}
