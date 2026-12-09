package com.carped.inventory.quality.repository;

import com.carped.inventory.quality.dto.Responses.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** Listados con joins (solo lectura). */
@Repository @RequiredArgsConstructor
public class QualityQueryRepository {
    public record PageData<T>(List<T> items, long total) {}
    private final JdbcTemplate jdbc;

    private static final RowMapper<IncidentResponse> INCIDENT = (rs, i) -> new IncidentResponse(rs.getLong("id"), rs.getLong("asset_id"), rs.getString("code"),
            rs.getString("name"), rs.getString("type"), rs.getString("status"), rs.getString("description"), rs.getString("reporter"),
            rs.getObject("reported_at", OffsetDateTime.class), rs.getString("employee"), rs.getString("decision"), rs.getString("resolution"),
            rs.getObject("resolved_at", OffsetDateTime.class));
    private static final String INCIDENT_SQL = """
        select x.id, x.asset_id, a.code, a.name, x.type, x.status, x.description, coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as reporter, x.reported_at, e.full_name as employee,
               x.decision, x.resolution, x.resolved_at
        from incident x join asset a on a.id = x.asset_id join app_user u on u.id = x.reported_by left join employee e on e.id = x.employee_id""";

    public IncidentResponse incident(Long id) { return jdbc.query(INCIDENT_SQL + " where x.id = ?", INCIDENT, id).stream().findFirst().orElse(null); }

    public PageData<IncidentResponse> incidents(String status, String type, Long assetId, int page, int size) {
        Filter f = new Filter().eq("x.status", status).eq("x.type", type).eq("x.asset_id", assetId);
        long total = jdbc.queryForObject("select count(*) from incident x" + f.where(), Long.class, f.args());
        List<IncidentResponse> items = jdbc.query(INCIDENT_SQL + f.where() + " order by x.id desc limit ? offset ?", INCIDENT, f.with(size, (long) page * size));
        return new PageData<>(items, total);
    }

    private static final RowMapper<InspectionResponse> INSPECTION = (rs, i) -> new InspectionResponse(rs.getLong("id"), rs.getLong("asset_id"), rs.getString("code"),
            rs.getString("name"), (Long) rs.getObject("incident_id"), rs.getString("email"), rs.getObject("inspected_at", OffsetDateTime.class),
            rs.getString("result"), rs.getString("condition_found"), rs.getString("notes"));
    private static final String INSPECTION_SQL = """
        select x.id, x.asset_id, a.code, a.name, x.incident_id, coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as email, x.inspected_at, x.result, x.condition_found, x.notes
        from inspection x join asset a on a.id = x.asset_id join app_user u on u.id = x.inspected_by""";

    public InspectionResponse inspection(Long id) { return jdbc.query(INSPECTION_SQL + " where x.id = ?", INSPECTION, id).stream().findFirst().orElse(null); }

    public PageData<InspectionResponse> inspections(Long assetId, int page, int size) {
        Filter f = new Filter().eq("x.asset_id", assetId);
        long total = jdbc.queryForObject("select count(*) from inspection x" + f.where(), Long.class, f.args());
        return new PageData<>(jdbc.query(INSPECTION_SQL + f.where() + " order by x.id desc limit ? offset ?", INSPECTION, f.with(size, (long) page * size)), total);
    }

    private static final RowMapper<MaintenanceResponse> MAINTENANCE = (rs, i) -> new MaintenanceResponse(rs.getLong("id"), rs.getLong("asset_id"), rs.getString("code"),
            rs.getString("name"), (Long) rs.getObject("incident_id"), rs.getString("kind"), rs.getString("status"), rs.getString("description"), rs.getString("vendor"),
            rs.getObject("started_at", OffsetDateTime.class), rs.getObject("finished_at", OffsetDateTime.class), rs.getBigDecimal("cost"), rs.getString("result_condition"));
    private static final String MAINTENANCE_SQL = """
        select x.id, x.asset_id, a.code, a.name, x.incident_id, x.kind, x.status, x.description, x.vendor, x.started_at, x.finished_at, x.cost, x.result_condition
        from maintenance_order x join asset a on a.id = x.asset_id""";

    public MaintenanceResponse maintenance(Long id) { return jdbc.query(MAINTENANCE_SQL + " where x.id = ?", MAINTENANCE, id).stream().findFirst().orElse(null); }

    public PageData<MaintenanceResponse> maintenance(String status, Long assetId, int page, int size) {
        Filter f = new Filter().eq("x.status", status).eq("x.asset_id", assetId);
        long total = jdbc.queryForObject("select count(*) from maintenance_order x" + f.where(), Long.class, f.args());
        return new PageData<>(jdbc.query(MAINTENANCE_SQL + f.where() + " order by x.id desc limit ? offset ?", MAINTENANCE, f.with(size, (long) page * size)), total);
    }

    private static final class Filter {
        private final StringBuilder sql = new StringBuilder();
        private final List<Object> args = new ArrayList<>();
        Filter eq(String column, Object value) {
            if (value != null) { sql.append(args.isEmpty() ? " where " : " and ").append(column).append(" = ?"); args.add(value); }
            return this;
        }
        String where() { return sql.toString(); }
        Object[] args() { return args.toArray(); }
        Object[] with(Object... more) { List<Object> all = new ArrayList<>(args); all.addAll(List.of(more)); return all.toArray(); }
    }
}
