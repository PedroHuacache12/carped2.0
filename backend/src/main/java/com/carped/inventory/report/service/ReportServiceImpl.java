package com.carped.inventory.report.service;

import com.carped.inventory.common.exception.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSetMetaData;
import java.sql.Types;
import java.time.LocalDate;
import java.util.*;

/** Todo se calcula con consultas reales sobre las tablas (ninguna cifra se guarda aparte). */
@Service @RequiredArgsConstructor @Transactional(readOnly = true)
class ReportServiceImpl implements ReportService {
    private static final String OPEN = "('PENDIENTE_CONFIRMACION','ACTIVA')";
    /** Estado operativo derivado (mismo criterio que la ficha de la herramienta). */
    private static final String STATUS = "case when a.lifecycle_status <> 'ACTIVO' then a.lifecycle_status "
            + "when exists (select 1 from custody_assignment c where c.asset_id = a.id and c.status in " + OPEN + ") then 'ASIGNADO' else 'DISPONIBLE' end";

    private record Def(String title, List<String> params, String sql) {}

    private static final Map<String, Def> REPORTS = new LinkedHashMap<>();
    static {
        REPORTS.put("inventory", new Def("Inventario general", List.of(), """
            select a.code as "Código", a.name as "Herramienta", k.name as "Categoría", a.brand as "Marca", a.serial_number as "Serie",
                   a.physical_condition as "Condición", %s as "Estado", l.name as "Ubicación", e.full_name as "Custodio", a.acquisition_cost as "Costo"
            from asset a join asset_category k on k.id = a.category_id left join location l on l.id = a.current_location_id
            left join custody_assignment c on c.asset_id = a.id and c.status in %s left join employee e on e.id = c.employee_id
            order by a.code""".formatted(STATUS, OPEN)));
        REPORTS.put("custodies", new Def("Herramientas en custodia", List.of(), """
            select e.full_name as "Trabajador", a.code as "Código", a.name as "Herramienta", c.kind as "Tipo", c.status as "Estado",
                   c.delivered_at as "Entregada", c.expected_return_at as "Devolución prevista", w.code as "Trabajo"
            from custody_assignment c join asset a on a.id = c.asset_id join employee e on e.id = c.employee_id left join work_order w on w.id = c.work_order_id
            where c.status in %s order by e.full_name, a.code""".formatted(OPEN)));
        REPORTS.put("overdue", new Def("Devoluciones vencidas", List.of(), """
            select e.full_name as "Trabajador", a.code as "Código", a.name as "Herramienta", c.expected_return_at as "Debía devolver",
                   (current_date - c.expected_return_at::date) as "Días de atraso"
            from custody_assignment c join asset a on a.id = c.asset_id join employee e on e.id = c.employee_id
            where c.status in %s and c.expected_return_at < now() order by c.expected_return_at""".formatted(OPEN)));
        REPORTS.put("movements", new Def("Movimientos", List.of("from", "to"), """
            select m.occurred_at as "Fecha", a.code as "Código", a.name as "Herramienta", m.type as "Movimiento", e.full_name as "Trabajador",
                   lf.name as "Desde", lt.name as "Hacia", coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as "Registró", d.number as "Comprobante", m.reason as "Motivo"
            from asset_movement m join asset a on a.id = m.asset_id join app_user u on u.id = m.performed_by
            left join employee e on e.id = m.employee_id left join location lf on lf.id = m.from_location_id left join location lt on lt.id = m.to_location_id
            left join operation_document d on d.id = m.document_id
            where (cast(:from as date) is null or m.occurred_at >= cast(:from as date)) and (cast(:to as date) is null or m.occurred_at < cast(:to as date) + 1)
            order by m.id desc limit 5000"""));
        REPORTS.put("incidents", new Def("Daños y pérdidas", List.of("from", "to"), """
            select i.reported_at as "Fecha", a.code as "Código", a.name as "Herramienta", i.type as "Tipo", i.status as "Estado", i.description as "Descripción",
                   e.full_name as "Último custodio", i.decision as "Decisión", i.resolved_at as "Resuelto"
            from incident i join asset a on a.id = i.asset_id left join employee e on e.id = i.employee_id
            where (cast(:from as date) is null or i.reported_at >= cast(:from as date)) and (cast(:to as date) is null or i.reported_at < cast(:to as date) + 1)
            order by i.id desc"""));
        REPORTS.put("maintenance", new Def("Mantenimiento y costos", List.of("from", "to"), """
            select o.started_at as "Inicio", a.code as "Código", a.name as "Herramienta", o.kind as "Tipo", o.status as "Estado", o.vendor as "Proveedor",
                   o.finished_at as "Fin", o.cost as "Costo", o.result_condition as "Resultado"
            from maintenance_order o join asset a on a.id = o.asset_id
            where (cast(:from as date) is null or o.started_at >= cast(:from as date)) and (cast(:to as date) is null or o.started_at < cast(:to as date) + 1)
            order by o.id desc"""));
        REPORTS.put("idle", new Def("Herramientas sin movimiento", List.of("days"), """
            select a.code as "Código", a.name as "Herramienta", l.name as "Ubicación", max(m.occurred_at) as "Último movimiento",
                   (current_date - max(m.occurred_at)::date) as "Días sin movimiento"
            from asset a join asset_movement m on m.asset_id = a.id left join location l on l.id = a.current_location_id
            where a.lifecycle_status = 'ACTIVO' and not exists (select 1 from custody_assignment c where c.asset_id = a.id and c.status in %s)
            group by a.id, l.name having max(m.occurred_at) < now() - make_interval(days => coalesce(:days, 30))
            order by max(m.occurred_at)""".formatted(OPEN)));
        REPORTS.put("in-transit", new Def("Herramientas en tránsito", List.of(), """
            select a.code as "Código", a.name as "Herramienta", lf.name as "Sale de", lt.name as "Va hacia",
                   (select max(m.occurred_at) from asset_movement m where m.asset_id = a.id and m.type = 'TRASLADO_SALIDA') as "Salió"
            from asset a left join location lf on lf.id = a.current_location_id join location lt on lt.id = a.in_transit_to_id order by a.code"""));
        REPORTS.put("work-tools", new Def("Herramientas por trabajo (pedido vs entregado)", List.of(), """
            select w.code as "Trabajo", w.name as "Nombre", p.name as "Obra", w.status as "Estado",
                   coalesce(sum(r.quantity) filter (where r.status in ('SOLICITADO','APROBADO','ENTREGADO','DEVUELTO')), 0) as "Pedidas",
                   coalesce(sum(r.quantity) filter (where r.status in ('ENTREGADO','DEVUELTO')), 0) as "Entregadas",
                   (select count(*) from custody_assignment c where c.work_order_id = w.id and c.status in %s) as "En uso ahora"
            from work_order w join project p on p.id = w.project_id left join work_order_asset r on r.work_order_id = w.id
            group by w.id, p.name order by w.id desc""".formatted(OPEN)));
    }

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    @Override @PreAuthorize("hasAuthority('report:read')")
    public Map<String, Object> dashboard() {
        Map<String, Object> d = new LinkedHashMap<>();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String s : List.of("DISPONIBLE", "ASIGNADO", "EN_MANTENIMIENTO", "FUERA_DE_SERVICIO", "PERDIDO", "BAJA")) byStatus.put(s, 0L);
        jdbc.query("select " + STATUS + " as st, count(*) from asset a group by 1", rs -> { byStatus.put(rs.getString(1), rs.getLong(2)); });
        d.put("byStatus", byStatus);
        d.put("totalAssets", byStatus.values().stream().mapToLong(Long::longValue).sum());
        d.put("overdueCustodies", count("select count(*) from custody_assignment where status in " + OPEN + " and expected_return_at < now()"));
        d.put("pendingDeliveries", count("select count(*) from operation_document where type = 'ENTREGA' and status = 'PENDIENTE_CONFIRMACION'"));
        d.put("transfersInTransit", count("select count(*) from asset where in_transit_to_id is not null"));
        d.put("openIncidents", count("select count(*) from incident where status = 'ABIERTO'"));
        d.put("openMaintenance", count("select count(*) from maintenance_order where status = 'ABIERTA'"));
        d.put("workOrdersInProgress", count("select count(*) from work_order where status = 'IN_PROGRESS'"));
        d.put("pendingRequests", count("select count(*) from work_order_asset where status = 'SOLICITADO'"));
        d.put("topHolders", jdbc.queryForList("select e.id as \"employeeId\", e.full_name as \"employee\", count(*) as \"tools\" from custody_assignment c join employee e on e.id = c.employee_id "
                + "where c.status in " + OPEN + " group by e.id order by count(*) desc, e.full_name limit 5"));
        d.put("byCategory", jdbc.queryForList("select k.name as \"name\", count(*) as \"count\" from asset a join asset_category k on k.id = a.category_id where a.lifecycle_status <> 'BAJA' group by k.name order by count(*) desc limit 8"));
        d.put("movementsLast7Days", jdbc.queryForList("select to_char(g.day, 'YYYY-MM-DD') as \"day\", (select count(*) from asset_movement m where m.occurred_at::date = g.day) as \"count\" "
                + "from generate_series(current_date - 6, current_date, interval '1 day') as g(day) order by g.day"));
        return d;
    }

    private long count(String sql) { Long n = jdbc.queryForObject(sql, Long.class); return n == null ? 0 : n; }

    @Override @PreAuthorize("hasAuthority('report:read')")
    public List<ReportInfo> catalog() { return REPORTS.entrySet().stream().map(e -> new ReportInfo(e.getKey(), e.getValue().title(), e.getValue().params())).toList(); }

    @Override @PreAuthorize("hasAuthority('report:read')")
    public Table run(String name, LocalDate from, LocalDate to, Integer days) {
        Def def = REPORTS.get(name);
        if (def == null) throw new NotFoundException("Reporte no encontrado: " + name);
        MapSqlParameterSource p = new MapSqlParameterSource();
        if (def.params().contains("from")) p.addValue("from", from == null ? null : java.sql.Date.valueOf(from), Types.DATE);
        if (def.params().contains("to")) p.addValue("to", to == null ? null : java.sql.Date.valueOf(to), Types.DATE);
        if (def.params().contains("days")) p.addValue("days", days, Types.INTEGER);
        return named.query(def.sql(), p, rs -> {
            ResultSetMetaData md = rs.getMetaData();
            List<String> cols = new ArrayList<>();
            for (int i = 1; i <= md.getColumnCount(); i++) cols.add(md.getColumnLabel(i));
            List<List<Object>> rows = new ArrayList<>();
            while (rs.next()) {
                List<Object> row = new ArrayList<>();
                for (int i = 1; i <= cols.size(); i++) { Object v = rs.getObject(i); row.add(v == null ? null : v instanceof java.sql.Timestamp || v instanceof java.time.temporal.TemporalAccessor ? rs.getString(i) : v); }
                rows.add(row);
            }
            return new Table(name, def.title(), cols, rows);
        });
    }

    @Override @PreAuthorize("hasAuthority('report:export')")
    public String toCsv(Table t) {
        StringBuilder sb = new StringBuilder("﻿");   // BOM: Excel abre el UTF-8 con tildes correctas
        sb.append(String.join(",", t.columns().stream().map(ReportServiceImpl::cell).toList())).append("\r\n");
        for (List<Object> row : t.rows()) sb.append(String.join(",", row.stream().map(v -> cell(v == null ? "" : v.toString())).toList())).append("\r\n");
        return sb.toString();
    }

    /** Neutraliza fórmulas (=, +, -, @) para que una celda con texto malicioso no se ejecute al abrirla en Excel. */
    private static String cell(String s) {
        if (!s.isEmpty() && "=+@".indexOf(s.charAt(0)) >= 0) s = "'" + s;
        return s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
