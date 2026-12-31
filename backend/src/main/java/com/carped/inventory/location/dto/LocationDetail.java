package com.carped.inventory.location.dto;

import java.util.UUID;

/** Una ubicación con su ruta legible (Almacén › Altillo 1 › Estante 3): lo que muestra la pantalla del estante y su etiqueta. */
public record LocationDetail(Long id, UUID publicId, String code, String name, String typeName, Long parentId, String path, long assetCount) {}
