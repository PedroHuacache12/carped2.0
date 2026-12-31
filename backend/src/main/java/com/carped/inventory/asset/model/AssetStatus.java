package com.carped.inventory.asset.model;

/** Estado de la herramienta. Cambia solo con un movimiento CAMBIO_ESTADO (queda en el historial). */
public enum AssetStatus { DISPONIBLE, EN_REPARACION, DANADA, PERDIDA, BAJA }
