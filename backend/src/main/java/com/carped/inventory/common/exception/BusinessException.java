package com.carped.inventory.common.exception;

/** Regla de negocio violada. {@code code} es estable y sirve al frontend (ej. ASSET_NOT_AVAILABLE). */
public class BusinessException extends RuntimeException {
    private final String code;
    public BusinessException(String code, String message) { super(message); this.code = code; }
    public String getCode() { return code; }
}
