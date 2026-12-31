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
    private record Def(String title, List<String> params, String sql) {}
    private static final Map<String, Def> REPORTS = new LinkedHashMap<>();
    /** Ruta legible de una ubicación (Almacén › Altillo › Estante) a partir de su ruta de ids. */
    private static final String PATH = """
        (select string_agg(x.name, ' › ' order by x.depth) from location x
         where l.path like concat(x.path, '%'))""";
    static {
        REPORTS.put("inventory", new Def("Inventario por ubicación", List.of(), """
            select %s as "Ubicación", l.code as "Código de ubicación", a.code as "Código", a.name as "Herramienta", k.name as "Categoría",
                   a.brand as "Marca", a.model as "Modelo", a.serial_number as "Serie", a.status as "Estado", a.acquisition_cost as "Costo"
            from asset a join asset_category k on k.id = a.category_id left join location l on l.id = a.current_location_id
            where a.status <> 'BAJA' order by 1 nulls first, a.code""".formatted(PATH)));
        REPORTS.put("movements", new Def("Movimientos", List.of("from", "to"), """
            select m.occurred_at as "Fecha", a.code as "Código", a.name as "Herramienta", m.type as "Movimiento",
                   lf.name as "Desde", lt.name as "Hacia", m.status_before as "Estado anterior", m.status_after as "Estado nuevo",
                   coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as "Registró", m.notes as "Nota"
            from asset_movement m join asset a on a.id = m.asset_id join app_user u on u.id = m.performed_by
            left join location lf on lf.id = m.from_location_id left join location lt on lt.id = m.to_location_id
            where (cast(:from as date) is null or m.occurred_at >= cast(:from as date)) and (cast(:to as date) is null or m.occurred_at < cast(:to as date) + 1)
            order by m.id desc limit 5000"""));
        REPORTS.put("no-location", new Def("Herramientas sin ubicación", List.of(), """
            select a.code as "Código", a.name as "Herramienta", k.name as "Categoría", a.status as "Estado", a.created_at as "Registrada"
            from asset a join asset_category k on k.id = a.category_id
            where a.current_location_id is null and a.status <> 'BAJA' order by a.code"""));
        REPORTS.put("not-available", new Def("En reparación, dañadas, perdidas y de baja", List.of(), """
            select a.status as "Estado", a.code as "Código", a.name as "Herramienta", l.name as "Ubicación",
                   (select max(m.occurred_at) from asset_movement m where m.asset_id = a.id and m.type = 'CAMBIO_ESTADO') as "Desde",
                   (select m.notes from asset_movement m where m.asset_id = a.id and m.type = 'CAMBIO_ESTADO' order by m.id desc limit 1) as "Nota"
            from asset a left join location l on l.id = a.current_location_id
            where a.status <> 'DISPONIBLE' order by a.status, a.code"""));
    }

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate named;

    @Override @PreAuthorize("hasAuthority('report:read')")
    public Map<String, Object> dashboard() {
        Map<String, Object> d = new LinkedHashMap<>();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (String st : List.of("DISPONIBLE", "EN_REPARACION", "DANADA", "PERDIDA", "BAJA")) byStatus.put(st, 0L);
        jdbc.query("select status, count(*) from asset group by status", rs -> { byStatus.put(rs.getString(1), rs.getLong(2)); });
        d.put("byStatus", byStatus);
        d.put("totalAssets", byStatus.entrySet().stream().filter(e -> !e.getKey().equals("BAJA")).mapToLong(Map.Entry::getValue).sum());
        d.put("withoutLocation", count("select count(*) from asset where current_location_id is null and status <> 'BAJA'"));
        d.put("byCategory", jdbc.queryForList("select k.name as \"name\", count(*) as \"count\" from asset a join asset_category k on k.id = a.category_id where a.status <> 'BAJA' group by k.name order by count(*) desc limit 8"));
        d.put("recent", jdbc.queryForList("""
            select m.occurred_at as "at", m.type as "type", a.id as "assetId", a.code as "assetCode", a.name as "assetName",
                   lt.name as "toLocation", m.status_after as "statusAfter"
            from asset_movement m join asset a on a.id = m.asset_id left join location lt on lt.id = m.to_location_id
            order by m.id desc limit 10"""));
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

    @Override @PreAuthorize("hasAuthority('report:read')")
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
