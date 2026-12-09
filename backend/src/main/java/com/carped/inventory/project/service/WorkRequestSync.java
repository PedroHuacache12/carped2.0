package com.carped.inventory.project.service;

import com.carped.inventory.common.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;

/**
 * Puente entre custodia y solicitudes: cuando una herramienta se entrega/devuelve/revierte contra un trabajo,
 * la solicitud correspondiente cambia de estado (lo requerido ≠ lo asignado, pero se concilian aquí).
 * Se ejecuta dentro de la transacción de la operación de custodia.
 */
@Component @RequiredArgsConstructor
public class WorkRequestSync {
    private final JdbcTemplate jdbc;

    /** Un trabajo cerrado o suspendido no recibe herramientas; si tiene equipo, el receptor debe pertenecer a él. */
    public void requireDeliverable(Long workOrderId, Long employeeId) {
        List<Map<String, Object>> rows = jdbc.queryForList("select status from work_order where id = ?", workOrderId);
        if (rows.isEmpty()) return;
        String s = (String) rows.get(0).get("status");
        if (!s.equals("PLANNED") && !s.equals("IN_PROGRESS"))
            throw new BusinessException("WORK_CLOSED", "El trabajo está " + s + ": no admite entregas");
        Integer team = jdbc.queryForObject("select count(*) from work_order_employee where work_order_id = ?", Integer.class, workOrderId);
        Integer member = jdbc.queryForObject("select count(*) from work_order_employee where work_order_id = ? and employee_id = ?", Integer.class, workOrderId, employeeId);
        if (team != null && team > 0 && member == 0)
            throw new BusinessException("WORKER_NOT_ON_JOB", "El trabajador no pertenece al equipo de este trabajo");
    }

    public void delivered(Long workOrderId, Long assetId, Long categoryId) {
        if (workOrderId == null) return;
        if (jdbc.update("update work_order_asset set status = 'ENTREGADO' where work_order_id = ? and asset_id = ? and status = 'APROBADO'", workOrderId, assetId) > 0) return;
        List<Map<String, Object>> cat = jdbc.queryForList(
                "select id, quantity, requested_by, approved_by from work_order_asset where work_order_id = ? and asset_id is null and category_id = ? and status = 'APROBADO' order by id limit 1",
                workOrderId, categoryId);
        if (cat.isEmpty()) return;   // entrega sin solicitud previa: se permite (el almacén decide), queda registrada en la custodia
        Map<String, Object> r = cat.get(0);
        long id = ((Number) r.get("id")).longValue();
        if (((Number) r.get("quantity")).intValue() > 1) {
            jdbc.update("update work_order_asset set quantity = quantity - 1 where id = ?", id);
            jdbc.update("insert into work_order_asset(work_order_id, asset_id, category_id, quantity, status, requested_by, approved_by) values (?, ?, ?, 1, 'ENTREGADO', ?, ?)",
                    workOrderId, assetId, categoryId, r.get("requested_by"), r.get("approved_by"));
        } else {
            jdbc.update("update work_order_asset set asset_id = ?, status = 'ENTREGADO' where id = ?", assetId, id);
        }
    }

    public void returned(Long workOrderId, Long assetId) { latest(workOrderId, assetId, "ENTREGADO", "DEVUELTO"); }
    public void returnReverted(Long workOrderId, Long assetId) { latest(workOrderId, assetId, "DEVUELTO", "ENTREGADO"); }
    public void deliveryReverted(Long workOrderId, Long assetId) { latest(workOrderId, assetId, "ENTREGADO", "APROBADO"); }

    private void latest(Long workOrderId, Long assetId, String from, String to) {
        if (workOrderId == null) return;
        jdbc.update("update work_order_asset set status = ? where id = (select max(id) from work_order_asset where work_order_id = ? and asset_id = ? and status = ?)",
                to, workOrderId, assetId, from);
    }
}
