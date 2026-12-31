package com.carped.inventory.location.dto;

import java.util.ArrayList;
import java.util.List;

/** assetCount incluye los activos de todo el subárbol. x, z, rotY: lugar en el plano 3D (null = sin ubicar). */
public record LocationNode(Long id, Long parentId, String typeCode, String typeName, String code, String name,
                           String path, int depth, long assetCount, Double x, Double z, Double rotY, List<LocationNode> children) {
    public static LocationNode of(com.carped.inventory.location.model.Location l, String typeCode, String typeName, long count) {
        return new LocationNode(l.getId(), l.getParentId(), typeCode, typeName, l.getCode(), l.getName(), l.getPath(), l.getDepth(), count,
                d(l.getPosX()), d(l.getPosZ()), d(l.getRotY()), new ArrayList<>());
    }
    private static Double d(java.math.BigDecimal v) { return v == null ? null : v.doubleValue(); }
}
