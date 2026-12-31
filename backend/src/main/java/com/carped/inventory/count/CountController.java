package com.carped.inventory.count;

import com.carped.inventory.count.CountService.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1/counts") @RequiredArgsConstructor
public class CountController {
    public record OpenRequest(@NotNull Long locationId, @Size(max = 500) String notes) {}
    public record ScanRequest(@NotBlank @Size(max = 300) String code) {}
    public record MoveHereRequest(@NotEmpty @Size(max = 500) List<Long> assetIds) {}
    public record CloseRequest(boolean markMissingAsLost) {}

    private final CountService service;

    @GetMapping @PreAuthorize("hasAuthority('asset:read')")
    public List<CountRow> list(@RequestParam(required = false) Long locationId, @RequestParam(required = false) String status) {
        return service.list(locationId, status == null || status.isBlank() ? null : status.trim().toUpperCase());
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('asset:read')")
    public Detail detail(@PathVariable Long id) { return service.detail(id); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('asset:write')")
    public Detail open(@Valid @RequestBody OpenRequest req) { return service.open(req.locationId(), req.notes()); }

    @PostMapping("/{id}/scan") @PreAuthorize("hasAuthority('asset:write')")
    public ScanResult scan(@PathVariable Long id, @Valid @RequestBody ScanRequest req) { return service.scan(id, req.code()); }

    @DeleteMapping("/{id}/scan/{assetId}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('asset:write')")
    public void unscan(@PathVariable Long id, @PathVariable Long assetId) { service.unscan(id, assetId); }

    @PostMapping("/{id}/move-here") @PreAuthorize("hasAuthority('asset:write')")
    public Detail moveHere(@PathVariable Long id, @Valid @RequestBody MoveHereRequest req) { return service.moveHere(id, req.assetIds()); }

    @PostMapping("/{id}/close") @PreAuthorize("hasAuthority('asset:write')")
    public Detail close(@PathVariable Long id, @RequestBody CloseRequest req) { return service.close(id, req.markMissingAsLost()); }
}
