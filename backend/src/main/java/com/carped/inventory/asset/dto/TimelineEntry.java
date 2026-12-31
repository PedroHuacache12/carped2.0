package com.carped.inventory.asset.dto;

import java.time.OffsetDateTime;

/** source = MOVEMENT (historial) o AUDIT (cambio de datos; diff es un JSON {campo:{from,to}}). */
public record TimelineEntry(String source, Long id, OffsetDateTime at, String type, String by,
                            String fromLocation, String toLocation, String statusBefore, String statusAfter, String notes, String diff) {}
