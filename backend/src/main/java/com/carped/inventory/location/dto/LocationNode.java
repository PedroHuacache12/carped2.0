package com.carped.inventory.location.dto;

import java.util.ArrayList;
import java.util.List;

/** assetCount incluye los activos de todo el subárbol. */
public record LocationNode(Long id, Long parentId, String typeCode, String typeName, String code, String name,
                           String path, int depth, long assetCount, List<LocationNode> children) {
    public LocationNode withChildren(List<LocationNode> c) {
        return new LocationNode(id, parentId, typeCode, typeName, code, name, path, depth, assetCount, c);
    }
    public static LocationNode leaf(Long id, Long parentId, String typeCode, String typeName, String code, String name, String path, int depth, long count) {
        return new LocationNode(id, parentId, typeCode, typeName, code, name, path, depth, count, new ArrayList<>());
    }
}
