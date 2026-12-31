package com.carped.inventory.database;

import com.carped.inventory.PostgresTestConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Prueba que la BASE DE DATOS (no solo el código) impone las reglas críticas.
 * Corre contra PostgreSQL real. Cada prueba crea sus propios datos con nombres únicos.
 */
@SpringBootTest
@Import(PostgresTestConfig.class)
class DatabaseGuaranteesTest {
    @Autowired JdbcTemplate jdbc;
    long userId, categoryId;

    @BeforeEach void base() {
        userId = jdbc.queryForObject("SELECT id FROM app_user ORDER BY id LIMIT 1", Long.class);
        categoryId = jdbc.queryForObject("INSERT INTO asset_category(name) VALUES (?) RETURNING id", Long.class, "cat-" + uid());
    }

    static String uid() { return UUID.randomUUID().toString().substring(0, 12); }

    long asset() {
        return jdbc.queryForObject("INSERT INTO asset(name, category_id) VALUES ('Taladro', ?) RETURNING id", Long.class, categoryId);
    }
    long movement(long assetId, String type) {
        return jdbc.queryForObject("INSERT INTO asset_movement(asset_id, type, performed_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, assetId, type, userId);
    }

    // ---------- historial inmutable ----------
    @Test void movementCannotBeUpdatedOrDeleted() {
        long m = movement(asset(), "REGISTRO");
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE asset_movement SET notes='x' WHERE id=?", m));
        assertThrows(DataAccessException.class, () -> jdbc.update("DELETE FROM asset_movement WHERE id=?", m));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE id=?", Integer.class, m));
    }

    @Test void auditLogCannotBeUpdatedOrDeleted() {
        long id = jdbc.queryForObject("INSERT INTO audit_log(entity_type, entity_id, action) VALUES ('asset', 1, 'CREATE') RETURNING id", Long.class);
        assertThrows(DataAccessException.class, () -> jdbc.update("UPDATE audit_log SET action='UPDATE' WHERE id=?", id));
        assertThrows(DataAccessException.class, () -> jdbc.update("DELETE FROM audit_log WHERE id=?", id));
    }

    @Test void onlyKnownMovementTypesAndStatusesAreAccepted() {
        long a = asset();
        assertThrows(DataIntegrityViolationException.class, () -> movement(a, "ENTREGA"));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("UPDATE asset SET status='ASIGNADO' WHERE id=?", a));
    }

    // ---------- baja ----------
    @Test void retiredAssetCannotBeMovedButCanChangeStatus() {
        long a = asset();
        jdbc.update("UPDATE asset SET status='BAJA' WHERE id=?", a);
        assertThrows(DataAccessException.class, () -> movement(a, "MOVIMIENTO"));
        assertDoesNotThrow(() -> movement(a, "CAMBIO_ESTADO"));
    }

    // ---------- herramientas y ubicaciones ----------
    @Test void assetGetsUniqueCodeAndPublicIdAutomatically() {
        long a = asset(), b = asset();
        var rows = jdbc.queryForList("SELECT code, public_id, status FROM asset WHERE id IN (?, ?)", a, b);
        assertTrue(rows.get(0).get("code").toString().matches("HER-\\d{6}"));
        assertEquals("DISPONIBLE", rows.get(0).get("status"));
        assertNotEquals(rows.get(0).get("code"), rows.get(1).get("code"));
        assertNotEquals(rows.get(0).get("public_id"), rows.get(1).get("public_id"));
    }

    @Test void siblingLocationNamesAreUniqueCaseInsensitiveEvenAtRoot() {
        String name = "Almacén " + uid();
        String sql = "INSERT INTO location(type_id, name, path, depth) VALUES ((SELECT id FROM location_type WHERE code='ALMACEN'), ?, '/p/', 1)";
        jdbc.update(sql, name);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, name.toUpperCase()));
    }

    @Test void locationCodesAreUnique() {
        String code = "E-" + uid();
        String sql = "INSERT INTO location(type_id, name, code, path, depth) VALUES ((SELECT id FROM location_type WHERE code='ESTANTE'), ?, ?, '/q/', 1)";
        jdbc.update(sql, "Est " + uid(), code);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, "Est " + uid(), code));
    }

    // ---------- roles ----------
    @Test void roleMatrix() {
        assertEquals(0, count("AUDITOR", "asset:write", "location:manage", "user:manage", "role:manage", "settings:manage"));
        assertEquals(3, count("AUDITOR", "asset:read", "location:read", "report:read"));
        assertEquals(0, count("ALMACENERO", "user:manage", "role:manage", "settings:manage"));
        assertEquals(5, count("ALMACENERO", "asset:read", "asset:write", "location:read", "location:manage", "report:read"));
        int all = jdbc.queryForObject("SELECT count(*) FROM permission", Integer.class);
        assertEquals(all, jdbc.queryForObject("SELECT count(*) FROM role_permission rp JOIN role r ON r.id=rp.role_id WHERE r.code='ADMIN'", Integer.class));
    }

    private int count(String role, String... perms) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM role_permission rp JOIN role r ON r.id=rp.role_id JOIN permission p ON p.id=rp.permission_id
            WHERE r.code = ? AND p.code = ANY (?)""", Integer.class, role, perms);
    }
}
