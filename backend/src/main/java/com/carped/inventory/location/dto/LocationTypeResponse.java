package com.carped.inventory.location.dto;

/** usedBy = ubicaciones activas que usan este tipo (si es > 0 no se puede desactivar). */
public record LocationTypeResponse(Long id, String code, String name, boolean active, long usedBy) {}
