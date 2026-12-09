package com.carped.inventory.asset.dto;

import com.carped.inventory.asset.model.LifecycleStatus;
import com.carped.inventory.asset.model.PhysicalCondition;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record AssetResponse(Long id, UUID publicId, String code, String name, String description, Long categoryId, String categoryName,
                            String brand, String model, String serialNumber, LocalDate acquiredOn, String supplier, BigDecimal acquisitionCost,
                            PhysicalCondition physicalCondition, LifecycleStatus lifecycleStatus, String operationalStatus,
                            Long locationId, String locationName, String locationPath,
                            Long custodianId, String custodianName, String custodyKind, String notes, Long photoAttachmentId) {}
