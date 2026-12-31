package com.carped.inventory.location.controller;

import com.carped.inventory.location.dto.*;
import com.carped.inventory.location.service.LocationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class LocationController {
    private final LocationService service;

    @GetMapping("/locations/tree") @PreAuthorize("hasAuthority('location:read')")
    public List<LocationNode> tree() { return service.tree(); }

    @GetMapping("/locations/{id}") @PreAuthorize("hasAuthority('location:read')")
    public LocationDetail detail(@PathVariable Long id) { return service.detail(id); }

    /** Lo leído en la etiqueta de un estante: el UUID del QR o su código corto (ALT1-E03). */
    @GetMapping("/locations/lookup") @PreAuthorize("hasAuthority('location:read')")
    public LocationDetail lookup(@RequestParam String code) { return service.lookup(code); }

    @PostMapping("/locations") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('location:manage')")
    public LocationNode create(@Valid @RequestBody LocationRequest req) { return service.create(req); }

    @PutMapping("/locations/{id}") @PreAuthorize("hasAuthority('location:manage')")
    public LocationNode update(@PathVariable Long id, @Valid @RequestBody LocationUpdateRequest req) { return service.update(id, req); }

    @PostMapping("/locations/{id}/move") @PreAuthorize("hasAuthority('location:manage')")
    public LocationNode move(@PathVariable Long id, @RequestBody LocationMoveRequest req) { return service.move(id, req); }

    @PostMapping("/locations/{id}/levels") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('location:manage')")
    public List<LocationNode> addLevels(@PathVariable Long id, @Valid @RequestBody LevelsRequest req) { return service.addLevels(id, req); }

    @PutMapping("/locations/{id}/layout") @PreAuthorize("hasAuthority('location:manage')")
    public LocationNode layout(@PathVariable Long id, @Valid @RequestBody LayoutRequest req) { return service.layout(id, req); }

    @PostMapping("/locations/{id}/deactivate") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('location:manage')")
    public void deactivate(@PathVariable Long id) { service.deactivate(id); }

    @GetMapping("/location-types") @PreAuthorize("hasAuthority('location:read')")
    public List<LocationTypeResponse> types() { return service.types(); }

    @GetMapping("/location-types/all") @PreAuthorize("hasAuthority('settings:manage')")
    public List<LocationTypeResponse> allTypes() { return service.allTypes(); }

    @PostMapping("/location-types") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('settings:manage')")
    public LocationTypeResponse createType(@Valid @RequestBody LocationTypeRequest req) { return service.createType(req); }

    @PutMapping("/location-types/{id}") @PreAuthorize("hasAuthority('settings:manage')")
    public LocationTypeResponse renameType(@PathVariable Long id, @Valid @RequestBody LocationTypeRequest req) { return service.renameType(id, req); }

    @PostMapping("/location-types/{id}/deactivate") @PreAuthorize("hasAuthority('settings:manage')")
    public LocationTypeResponse deactivateType(@PathVariable Long id) { return service.setTypeActive(id, false); }

    @PostMapping("/location-types/{id}/activate") @PreAuthorize("hasAuthority('settings:manage')")
    public LocationTypeResponse activateType(@PathVariable Long id) { return service.setTypeActive(id, true); }
}
