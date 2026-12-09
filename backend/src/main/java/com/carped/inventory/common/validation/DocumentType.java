package com.carped.inventory.common.validation;

import java.util.regex.Pattern;

/** Tipos de documento de identidad y su formato. Sin tipo se asume DNI. */
public enum DocumentType {
    DNI("[0-9]{8}"),
    CE("[A-Z0-9]{9,12}"),          // carné de extranjería
    PASAPORTE("[A-Z0-9]{6,20}"),
    PTP("[A-Z0-9]{9,15}"),         // permiso temporal de permanencia
    OTRO("[A-Z0-9]{6,20}");

    private final Pattern format;
    DocumentType(String regex) { this.format = Pattern.compile(regex); }

    public static DocumentType of(String code) { return code == null || code.isBlank() ? DNI : valueOf(code.trim().toUpperCase()); }

    /** Mayúsculas y sin espacios: así "ab 123" y "AB123" son el mismo documento. */
    public static String normalize(String number) { return number == null || number.isBlank() ? null : number.replaceAll("\\s+", "").toUpperCase(); }

    /** Vacío = válido (el documento es opcional); si viene, debe cumplir el formato del tipo. */
    public static boolean isValid(String type, String number) {
        String n = normalize(number);
        if (n == null) return true;
        try { return of(type).format.matcher(n).matches(); } catch (IllegalArgumentException e) { return false; }
    }
}
