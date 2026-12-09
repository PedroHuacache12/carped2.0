package com.carped.inventory.custody.repository;

import com.carped.inventory.custody.dto.Responses.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Lecturas de comprobantes y custodias (solo consulta; las escrituras pasan por los servicios). */
@Repository @RequiredArgsConstructor
public class OperationQueryRepository {
    public record PageData<T>(List<T> items, long total) {}

    private final JdbcTemplate jdbc;

    public Optional<Operation> find(Long id) {
        List<Operation> header = jdbc.query("""
            select d.id, d.type, d.number, d.status, d.created_at, coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as email, d.notes,
                   (select e.full_name from asset_movement m join employee e on e.id = m.employee_id
                     where m.document_id = d.id order by m.id limit 1) as employee
            from operation_document d join app_user u on u.id = d.created_by where d.id = ?""",
                (rs, i) -> new Operation(rs.getLong("id"), rs.getString("number"), rs.getString("type"), rs.getString("status"),
                        rs.getObject("created_at", OffsetDateTime.class), rs.getString("email"), rs.getString("notes"),
                        rs.getString("employee"), List.of(), false), id);
        if (header.isEmpty()) return Optional.empty();
        Operation h = header.get(0);
        List<Line> lines = jdbc.query("""
            select m.id, m.asset_id, a.code, a.name, m.type, e.full_name as employee, lf.name as from_loc, lt.name as to_loc,
                   m.condition_after, m.reverses_movement_id
            from asset_movement m
            join asset a on a.id = m.asset_id
            left join employee e on e.id = m.employee_id
            left join location lf on lf.id = m.from_location_id
            left join location lt on lt.id = m.to_location_id
            where m.document_id = ? order by m.id""",
                (rs, i) -> new Line(rs.getLong("id"), rs.getLong("asset_id"), rs.getString("code"), rs.getString("name"), rs.getString("type"),
                        rs.getString("employee"), rs.getString("from_loc"), rs.getString("to_loc"), rs.getString("condition_after"),
                        (Long) rs.getObject("reverses_movement_id")), id);
        return Optional.of(new Operation(h.id(), h.number(), h.type(), h.status(), h.createdAt(), h.createdBy(), h.notes(), h.employee(), lines, false));
    }

    public PageData<OperationSummary> list(String type, String status, Long employeeId, int page, int size) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" where 1=1");
        if (type != null) { where.append(" and d.type = ?"); args.add(type); }
        if (status != null) { where.append(" and d.status = ?"); args.add(status); }
        if (employeeId != null) { where.append(" and exists (select 1 from asset_movement m where m.document_id = d.id and m.employee_id = ?)"); args.add(employeeId); }
        long total = jdbc.queryForObject("select count(*) from operation_document d" + where, Long.class, args.toArray());
        args.add(size); args.add((long) page * size);
        List<OperationSummary> items = jdbc.query("""
            select d.id, d.number, d.type, d.status, d.created_at, coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as email,
                   (select e.full_name from asset_movement m join employee e on e.id = m.employee_id where m.document_id = d.id order by m.id limit 1) as employee,
                   (select count(distinct m.asset_id) from asset_movement m where m.document_id = d.id) as assets
            from operation_document d join app_user u on u.id = d.created_by""" + where + " order by d.id desc limit ? offset ?",
                (rs, i) -> new OperationSummary(rs.getLong("id"), rs.getString("number"), rs.getString("type"), rs.getString("status"),
                        rs.getObject("created_at", OffsetDateTime.class), rs.getString("email"), rs.getString("employee"), rs.getInt("assets")),
                args.toArray());
        return new PageData<>(items, total);
    }

    /** Por defecto solo custodias abiertas (pendientes o activas). overdueOnly = devolución prevista ya vencida. */
    public PageData<Custody> custodies(String status, Long employeeId, boolean overdueOnly, int page, int size) {
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder();
        if (status != null) { where.append(" where c.status = ?"); args.add(status); }
        else where.append(" where c.status in ('PENDIENTE_CONFIRMACION','ACTIVA')");
        if (employeeId != null) { where.append(" and c.employee_id = ?"); args.add(employeeId); }
        if (overdueOnly) where.append(" and c.expected_return_at is not null and c.expected_return_at < now() and c.status in ('PENDIENTE_CONFIRMACION','ACTIVA')");
        String from = " from custody_assignment c join asset a on a.id = c.asset_id join employee e on e.id = c.employee_id join operation_document d on d.id = c.delivery_document_id";
        long total = jdbc.queryForObject("select count(*)" + from + where, Long.class, args.toArray());
        args.add(size); args.add((long) page * size);
        List<Custody> items = jdbc.query("""
            select c.id, c.asset_id, a.code, a.name, c.employee_id, e.full_name, c.kind, c.status, c.delivered_at, c.accepted_at, c.expected_return_at,
                   (c.expected_return_at is not null and c.expected_return_at < now() and c.status in ('PENDIENTE_CONFIRMACION','ACTIVA')) as overdue,
                   d.number""" + from + where + " order by c.delivered_at desc, c.id desc limit ? offset ?",
                (rs, i) -> new Custody(rs.getLong("id"), rs.getLong("asset_id"), rs.getString("code"), rs.getString("name"), rs.getLong("employee_id"),
                        rs.getString("full_name"), rs.getString("kind"), rs.getString("status"), rs.getObject("delivered_at", OffsetDateTime.class),
                        rs.getObject("accepted_at", OffsetDateTime.class), rs.getObject("expected_return_at", OffsetDateTime.class),
                        rs.getBoolean("overdue"), rs.getString("number")), args.toArray());
        return new PageData<>(items, total);
    }

    /** Datos extra para el comprobante impreso. */
    public Map<String, Object> receiptExtras(Long documentId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
            select e.code as employee_code, e.full_name as employee_name, c.kind, c.expected_return_at, c.no_work_reason, c.accepted_method,
                   (select w.name from work_order w where w.id = c.work_order_id) as work_order
            from custody_assignment c join employee e on e.id = c.employee_id
            where c.delivery_document_id = ? or c.closing_document_id = ? order by c.id limit 1""", documentId, documentId);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }
}
