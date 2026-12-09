package com.carped.inventory.identity.controller;

import com.carped.inventory.identity.dto.*;
import com.carped.inventory.identity.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
@PreAuthorize("hasAuthority('user:manage')")
public class UserController {
    private final UserService service;

    @GetMapping("/users") public List<UserResponse> list() { return service.list(); }

    @PostMapping("/users") @ResponseStatus(HttpStatus.CREATED)
    public UserResponse create(@Valid @RequestBody UserCreateRequest req) { return service.create(req); }

    @PutMapping("/users/{id}")
    public UserResponse update(@PathVariable Long id, @Valid @RequestBody UserUpdateRequest req) { return service.update(id, req); }

    @GetMapping("/roles") @PreAuthorize("hasAnyAuthority('user:manage','role:manage')") public List<RoleResponse> roles() { return service.roles(); }
}
