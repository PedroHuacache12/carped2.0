package com.carped.inventory.storage.controller;

import com.carped.inventory.storage.dto.AttachmentResponse;
import com.carped.inventory.storage.model.Attachment;
import com.carped.inventory.storage.service.AttachmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;

@RestController @RequestMapping("/api/v1") @RequiredArgsConstructor
public class AttachmentController {
    private final AttachmentService service;

    @PostMapping(value = "/assets/{assetId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED) @PreAuthorize("hasAuthority('asset:write')")
    public AttachmentResponse upload(@PathVariable Long assetId, @RequestParam("file") MultipartFile file) { return service.uploadToAsset(assetId, file); }

    @GetMapping("/assets/{assetId}/attachments") @PreAuthorize("hasAuthority('asset:read')")
    public List<AttachmentResponse> list(@PathVariable Long assetId) { return service.listForAsset(assetId); }

    @DeleteMapping("/attachments/{id}") @ResponseStatus(HttpStatus.NO_CONTENT) @PreAuthorize("hasAuthority('asset:write')")
    public void delete(@PathVariable Long id) { service.delete(id); }

    @GetMapping("/attachments/{id}/content") @PreAuthorize("hasAuthority('asset:read')")
    public ResponseEntity<byte[]> content(@PathVariable Long id) {
        Attachment a = service.metadata(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getMimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(a.getFileName(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(service.content(a));
    }
}
