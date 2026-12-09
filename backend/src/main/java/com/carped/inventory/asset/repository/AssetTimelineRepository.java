package com.carped.inventory.asset.repository;

import com.carped.inventory.asset.dto.TimelineEntry;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Línea de tiempo = libro mayor de movimientos + auditoría de cambios de datos, ordenada por hora de servidor. */
@Repository @RequiredArgsConstructor
public class AssetTimelineRepository {
    private final JdbcTemplate jdbc;

    public List<TimelineEntry> forAsset(Long assetId) {
        List<TimelineEntry> out = new ArrayList<>(jdbc.query("""
            select m.id, m.type, m.occurred_at, coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as by_user, e.full_name as employee,
                   lf.name as from_loc, lt.name as to_loc, m.reason, m.notes
            from asset_movement m
            join app_user u on u.id = m.performed_by
            left join employee e on e.id = m.employee_id
            left join location lf on lf.id = m.from_location_id
            left join location lt on lt.id = m.to_location_id
            where m.asset_id = ?""",
                (rs, i) -> new TimelineEntry("MOVEMENT", rs.getLong("id"), rs.getObject("occurred_at", OffsetDateTime.class), rs.getString("type"),
                        rs.getString("by_user"), rs.getString("employee"), rs.getString("from_loc"), rs.getString("to_loc"),
                        rs.getString("reason"), rs.getString("notes"), null), assetId));
        out.addAll(jdbc.query("""
            select a.id, a.action, a.changed_at, coalesce(nullif(trim(concat_ws(' ', u.first_name, u.paternal_surname, u.maternal_surname)), ''), u.username) as by_user, a.diff::text as diff
            from audit_log a left join app_user u on u.id = a.changed_by
            where a.entity_type = 'asset' and a.entity_id = ?""",
                (rs, i) -> new TimelineEntry("AUDIT", rs.getLong("id"), rs.getObject("changed_at", OffsetDateTime.class), rs.getString("action"),
                        rs.getString("by_user"), null, null, null, null, null, rs.getString("diff")), assetId));
        out.sort(Comparator.comparing(TimelineEntry::at).reversed());
        return out;
    }
}
