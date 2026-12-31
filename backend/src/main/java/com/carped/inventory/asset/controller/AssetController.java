package com.carped.inventory.asset.controller;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.service.AssetService;
import com.carped.inventory.asset.service.QrService;
import com.carped.inventory.common.web.PageResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

@RestController @RequestMapping("/api/v1/assets") @RequiredArgsConstructor
public class AssetController {
    private final AssetService service;
    private final QrService qr;

    @GetMapping @PreAuthorize("hasAuthority('asset:read')")
    public PageResponse<AssetResponse> search(@RequestParam(required = false) String q, @RequestParam(required = false) Long categoryId,
                                              @RequestParam(required = false) Long locationId, @RequestParam(required = false) String status,
                                              @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.search(q, categoryId, locationId, status, page, size);
    }

    @GetMapping("/{id}") @PreAuthorize("hasAuthority('asset:read')")
    public AssetResponse get(@PathVariable Long id) { return service.get(id); }

    /** Destino del QR: resuelve el UUID público de la etiqueta; exige sesión y permiso de lectura. */
    @GetMapping("/by-public-id/{publicId}") @PreAuthorize("hasAuthority('asset:read')")
    public AssetResponse byPublicId(@PathVariable UUID publicId) { return service.getByPublicId(publicId); }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('asset:write')")
    public AssetResponse create(@Valid @RequestBody AssetRequest req) { return service.create(req); }

    @PostMapping("/batch") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('asset:write')")
    public List<AssetResponse> createBatch(@Valid @RequestBody BatchRequest req) { return service.createBatch(req); }

    @PutMapping("/{id}") @PreAuthorize("hasAuthority('asset:write')")
    public AssetResponse update(@PathVariable Long id, @Valid @RequestBody AssetRequest req) { return service.update(id, req); }

    @PostMapping("/move") @PreAuthorize("hasAuthority('asset:write')")
    public List<AssetResponse> move(@Valid @RequestBody MoveRequest req) { return service.move(req); }

    @PostMapping("/{id}/status") @PreAuthorize("hasAuthority('asset:write')")
    public AssetResponse changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest req) { return service.changeStatus(id, req); }

    @GetMapping("/{id}/timeline") @PreAuthorize("hasAuthority('asset:read')")
    public List<TimelineEntry> timeline(@PathVariable Long id) { return service.timeline(id); }

    @GetMapping(value = "/{id}/qr.png", produces = MediaType.IMAGE_PNG_VALUE) @PreAuthorize("hasAuthority('asset:read')")
    public ResponseEntity<byte[]> qrPng(@PathVariable Long id, @RequestParam(defaultValue = "300") int size) {
        AssetResponse a = service.get(id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(qr.png(a.publicId(), Math.min(Math.max(size, 100), 1200)));
    }
}
