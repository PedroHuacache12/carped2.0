package com.carped.inventory.project.repository;

import com.carped.inventory.project.dto.Responses.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import java.util.List;

/** Lecturas con joins para armar las respuestas (solo consulta). */
@Repository @RequiredArgsConstructor
public class WorkQueryRepository {
    private final JdbcTemplate jdbc;

    public List<TeamMember> team(Long workOrderId) {
        return jdbc.query("select e.id, e.code, e.full_name from work_order_employee t join employee e on e.id = t.employee_id where t.work_order_id = ? order by e.full_name",
                (rs, i) -> new TeamMember(rs.getLong(1), rs.getString(2), rs.getString(3)), workOrderId);
    }

    public List<ToolRequestResponse> requests(Long workOrderId) {
        return jdbc.query("""
            select r.id, r.work_order_id, r.asset_id, a.code, a.name, r.category_id, c.name, r.quantity, r.status
            from work_order_asset r left join asset a on a.id = r.asset_id left join asset_category c on c.id = r.category_id
            where r.work_order_id = ? order by r.id""", (rs, i) -> request(rs), workOrderId);
    }

    public ToolRequestResponse request(Long id) {
        return jdbc.query("""
            select r.id, r.work_order_id, r.asset_id, a.code, a.name, r.category_id, c.name, r.quantity, r.status
            from work_order_asset r left join asset a on a.id = r.asset_id left join asset_category c on c.id = r.category_id
            where r.id = ?""", (rs, i) -> request(rs), id).stream().findFirst().orElse(null);
    }

    private static ToolRequestResponse request(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ToolRequestResponse(rs.getLong(1), rs.getLong(2), (Long) rs.getObject(3), rs.getString(4), rs.getString(5),
                (Long) rs.getObject(6), rs.getString(7), rs.getInt(8), rs.getString(9));
    }

    public String employeeName(Long id) {
        return id == null ? null : jdbc.query("select full_name from employee where id = ?", (rs, i) -> rs.getString(1), id).stream().findFirst().orElse(null);
    }

    public String projectName(Long id) {
        return jdbc.query("select name from project where id = ?", (rs, i) -> rs.getString(1), id).stream().findFirst().orElse(null);
    }
}
