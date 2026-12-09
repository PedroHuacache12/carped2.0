package com.carped.inventory.asset.dto;

import java.time.OffsetDateTime;

/** source = MOVEMENT (libro mayor) o AUDIT (cambio de datos; diff es un JSON {campo:{from,to}}). */
public record TimelineEntry(String source, Long id, OffsetDateTime at, String type, String by, String employee,
                            String fromLocation, String toLocation, String reason, String notes, String diff) {}
