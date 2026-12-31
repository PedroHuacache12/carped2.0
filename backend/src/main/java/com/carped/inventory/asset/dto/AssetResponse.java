package com.carped.inventory.asset.dto;

import com.carped.inventory.asset.model.AssetStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record AssetResponse(Long id, UUID publicId, String code, String name, String description, Long categoryId, String categoryName,
                            String brand, String model, String serialNumber, LocalDate acquiredOn, String supplier, BigDecimal acquisitionCost,
                            AssetStatus status, Long locationId, String locationName, String locationCode, String locationPath,
                            String notes, Long photoAttachmentId) {}
