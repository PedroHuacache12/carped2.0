package com.carped.inventory.asset.controller;

import com.carped.inventory.asset.dto.LabelRequest;
import com.carped.inventory.asset.dto.LabelTemplateResponse;
import com.carped.inventory.asset.service.LabelService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class LabelController {
    private final LabelService service;

    @GetMapping("/label-templates") @PreAuthorize("hasAuthority('asset:read')")
    public List<LabelTemplateResponse> templates() { return service.templates(); }

    @PostMapping(value = "/labels/pdf", produces = MediaType.APPLICATION_PDF_VALUE) @PreAuthorize("hasAuthority('asset:read')")
    public ResponseEntity<byte[]> pdf(@Valid @RequestBody LabelRequest req) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("etiquetas.pdf").build().toString())
                .contentType(MediaType.APPLICATION_PDF).body(service.pdf(req));
    }

    @PostMapping(value = "/labels/locations/pdf", produces = MediaType.APPLICATION_PDF_VALUE) @PreAuthorize("hasAuthority('location:read')")
    public ResponseEntity<byte[]> locationPdf(@Valid @RequestBody com.carped.inventory.asset.dto.LocationLabelRequest req) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("etiquetas-ubicaciones.pdf").build().toString())
                .contentType(MediaType.APPLICATION_PDF).body(service.locationPdf(req));
    }
}
