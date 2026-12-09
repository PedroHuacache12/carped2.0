package com.carped.inventory.storage.dto;

import java.time.OffsetDateTime;

public record AttachmentResponse(Long id, String fileName, String mimeType, long sizeBytes, OffsetDateTime uploadedAt) {}
