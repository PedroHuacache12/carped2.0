package com.carped.inventory.importer;

import java.util.List;

/** Resultado de revisar (o aplicar) un Excel de herramientas. action: CREAR | ACTUALIZAR | SIN_CAMBIOS | ERROR. */
public record ImportResult(int total, int created, int updated, int unchanged, int errors,
                           List<String> newCategories, List<String> newLocations, List<Row> rows) {
    public record Row(int row, String action, String code, String name, String category, String location, String status, List<String> errors) {}
}
