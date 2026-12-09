package com.carped.inventory.quality.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Enlace con custodia: una devolución en estado DANADO abre un incidente para que la herramienta pase por evaluación
 * (regla 15) en vez de quedar fuera de servicio sin dueño. Corre dentro de la transacción de la devolución.
 */
@Component @RequiredArgsConstructor
public class DamageIntake {
    private final JdbcTemplate jdbc;

    public void open(Long assetId, Long employeeId, Long custodyId, Long workOrderId, Long userId, String description) {
        jdbc.update("""
            insert into incident(asset_id, type, description, reported_by, employee_id, custody_assignment_id, work_order_id)
            select ?, 'DANO', ?, ?, ?, ?, ? where not exists (select 1 from incident where asset_id = ? and status = 'ABIERTO')""",
                assetId, description, userId, employeeId, custodyId, workOrderId, assetId);
    }

    /** Si se revierte la devolución, el daño reportado en ella deja de ser válido. */
    public void voidFor(Long assetId, Long custodyId, Long userId) {
        jdbc.update("""
            update incident set status = 'CERRADO', decision = 'ANULADO', resolution = 'Devolución revertida', resolved_by = ?, resolved_at = now()
            where asset_id = ? and custody_assignment_id = ? and status = 'ABIERTO'""", userId, assetId, custodyId);
    }
}
