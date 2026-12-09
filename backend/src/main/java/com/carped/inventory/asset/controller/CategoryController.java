package com.carped.inventory.asset.controller;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.asset.service.CategoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1/asset-categories") @RequiredArgsConstructor
public class CategoryController {
    private final CategoryService service;

    @GetMapping @PreAuthorize("hasAuthority('asset:read')")
    public List<CategoryResponse> list() { return service.list(); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('asset:write')")
    public CategoryResponse create(@Valid @RequestBody CategoryRequest req) { return service.create(req); }

    @PutMapping("/{id}") @PreAuthorize("hasAuthority('asset:write')")
    public CategoryResponse update(@PathVariable Long id, @Valid @RequestBody CategoryRequest req) { return service.update(id, req); }

    @PostMapping("/{id}/deactivate") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('asset:write')")
    public void deactivate(@PathVariable Long id) { service.deactivate(id); }
}
