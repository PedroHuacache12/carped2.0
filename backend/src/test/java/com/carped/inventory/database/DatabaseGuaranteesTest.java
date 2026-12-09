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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Prueba que la BASE DE DATOS (no solo el código) impone las reglas críticas.
 * Corre contra PostgreSQL real. Cada prueba crea sus propios datos con nombres únicos.
 */
@SpringBootTest
@Import(PostgresTestConfig.class)
class DatabaseGuaranteesTest {
    @Autowired JdbcTemplate jdbc;
    long userId, categoryId, employeeId;

    @BeforeEach void base() {
        userId = jdbc.queryForObject("SELECT id FROM app_user ORDER BY id LIMIT 1", Long.class);
        categoryId = jdbc.queryForObject("INSERT INTO asset_category(name) VALUES (?) RETURNING id", Long.class, "cat-" + uid());
        employeeId = employee();
    }

    // ---------- helpers ----------
    static String uid() { return UUID.randomUUID().toString().substring(0, 12); }

    long employee() {
        return jdbc.queryForObject("INSERT INTO employee(code, full_name) VALUES (?, 'Juan Pérez') RETURNING id", Long.class, "E-" + uid());
    }
    long asset() {
        return jdbc.queryForObject("INSERT INTO asset(name, category_id) VALUES ('Taladro', ?) RETURNING id", Long.class, categoryId);
    }
    long document(String type) {
        return jdbc.queryForObject("INSERT INTO operation_document(type, number, created_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, type, "D-" + uid(), userId);
    }
    long openCustody(long assetId, long empId) {
        return jdbc.queryForObject("""
            INSERT INTO custody_assignment(asset_id, employee_id, kind, status, delivery_document_id, delivered_by, accepted_at, accepted_method)
            VALUES (?, ?, 'PERMANENTE', 'ACTIVA', ?, ?, now(), 'STOREKEEPER_ON_BEHALF') RETURNING id""",
                Long.class, assetId, empId, document("ENTREGA"), userId);
    }
    long movement(long assetId, String type) {
        return jdbc.queryForObject("INSERT INTO asset_movement(asset_id, type, performed_by) VALUES (?, ?, ?) RETURNING id",
                Long.class, assetId, type, userId);
    }

    // ---------- regla 1 y 19: una sola custodia abierta ----------
    @Test void secondOpenCustodyOnSameAssetIsRejected() {
        long a = asset();
        openCustody(a, employeeId);
        assertThrows(DataIntegrityViolationException.class, () -> openCustody(a, employee()));
    }

    @Test void afterClosingCustodyTheAssetCanBeAssignedAgain() {
        long a = asset();
        long c = openCustody(a, employeeId);
        jdbc.update("""
            UPDATE custody_assignment SET status='CERRADA', closed_at=now(), closed_reason='DEVUELTA',
                   closing_document_id=?, received_by=? WHERE id=?""", document("DEVOLUCION"), userId, c);
        assertDoesNotThrow(() -> openCustody(a, employee()));
    }

    @Test void concurrentDeliveriesOfTheSameAssetOnlyOneWins() throws Exception {
        long a = asset();
        int threads = 8;
        List<Long> employees = java.util.stream.LongStream.range(0, threads).map(i -> employee()).boxed().toList();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger(), rejected = new AtomicInteger();
        List<Future<?>> futures = employees.stream().map(e -> pool.submit(() -> {
            start.await();
            try { openCustody(a, e); ok.incrementAndGet(); }
            catch (DataIntegrityViolationException ex) { rejected.incrementAndGet(); }
            return null;
        })).collect(java.util.stream.Collectors.toList());
        start.countDown();
        for (Future<?> f : futures) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        assertEquals(1, ok.get());
        assertEquals(threads - 1, rejected.get());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE asset_id=?", Integer.class, a));
    }

    // ---------- reglas 10 y 20: historial inmutable ----------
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

    @Test void reversalMustPointToAnotherMovementAndOnlyOnce() {
        long a = asset();
        long original = movement(a, "ENTREGA");
        // tipo REVERSION sin referencia → rechazado
        assertThrows(DataIntegrityViolationException.class, () -> movement(a, "REVERSION"));
        // revertir una vez → ok; dos veces → rechazado
        jdbc.update("INSERT INTO asset_movement(asset_id, type, performed_by, reverses_movement_id) VALUES (?, 'REVERSION', ?, ?)", a, userId, original);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO asset_movement(asset_id, type, performed_by, reverses_movement_id) VALUES (?, 'REVERSION', ?, ?)", a, userId, original));
    }

    // ---------- regla 4: baja ----------
    @Test void retiredAssetAcceptsNoOperationalMovements() {
        long a = asset();
        jdbc.update("UPDATE asset SET lifecycle_status='BAJA' WHERE id=?", a);
        assertThrows(DataAccessException.class, () -> movement(a, "ENTREGA"));
        assertDoesNotThrow(() -> movement(a, "BAJA"));
    }

    // ---------- custodia: coherencia ----------
    @Test void temporalCustodyNeedsWorkOrderOrReason() {
        long a = asset();
        String sql = """
            INSERT INTO custody_assignment(asset_id, employee_id, kind, status, delivery_document_id, delivered_by, no_work_reason)
            VALUES (?, ?, 'TEMPORAL', 'PENDIENTE_CONFIRMACION', ?, ?, ?)""";
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, a, employeeId, document("ENTREGA"), userId, null));
        assertDoesNotThrow(() -> jdbc.update(sql, a, employeeId, document("ENTREGA"), userId, "Urgencia en tienda"));
    }

    @Test void activeCustodyRequiresAcceptance() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
            INSERT INTO custody_assignment(asset_id, employee_id, kind, status, delivery_document_id, delivered_by)
            VALUES (?, ?, 'PERMANENTE', 'ACTIVA', ?, ?)""", asset(), employeeId, document("ENTREGA"), userId));
    }

    @Test void closedCustodyRequiresWhoReceivedAndWhy() {
        long c = openCustody(asset(), employeeId);
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE custody_assignment SET status='CERRADA', closed_at=now() WHERE id=?", c));
    }

    @Test void sameDocumentIdempotencyKeyCannotRepeatForTheSameUser() {
        String key = uid();
        jdbc.update("INSERT INTO operation_document(type, number, created_by, idempotency_key) VALUES ('ENTREGA', ?, ?, ?)", "N-" + uid(), userId, key);
        assertThrows(DataIntegrityViolationException.class, () ->
                jdbc.update("INSERT INTO operation_document(type, number, created_by, idempotency_key) VALUES ('ENTREGA', ?, ?, ?)", "N-" + uid(), userId, key));
    }

    // ---------- activos y ubicaciones ----------
    @Test void assetGetsUniqueCodeAndPublicIdAutomatically() {
        long a = asset(), b = asset();
        var rows = jdbc.queryForList("SELECT code, public_id FROM asset WHERE id IN (?, ?)", a, b);
        assertTrue(rows.get(0).get("code").toString().matches("HER-\\d{6}"));
        assertNotEquals(rows.get(0).get("code"), rows.get(1).get("code"));
        assertNotEquals(rows.get(0).get("public_id"), rows.get(1).get("public_id"));
    }

    @Test void lostAssetCannotBeInTransit() {
        long a = asset();
        long loc = jdbc.queryForObject("INSERT INTO location(type_id, name, path, depth) VALUES ((SELECT id FROM location_type WHERE code='ALMACEN'), ?, '/x/', 1) RETURNING id", Long.class, "L-" + uid());
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("UPDATE asset SET lifecycle_status='PERDIDO', in_transit_to_id=? WHERE id=?", loc, a));
    }

    @Test void siblingLocationNamesAreUniqueCaseInsensitiveEvenAtRoot() {
        String name = "Almacén " + uid();
        String sql = "INSERT INTO location(type_id, name, path, depth) VALUES ((SELECT id FROM location_type WHERE code='ALMACEN'), ?, '/p/', 1)";
        jdbc.update(sql, name);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(sql, name.toUpperCase()));
    }

    // ---------- roles ----------
    @Test void roleMatrixMatchesTheProposal() {
        assertEquals(0, count("AUDITOR", "asset:write", "custody:deliver", "user:manage", "movement:reverse", "location:manage"));
        assertEquals(3, count("AUDITOR", "asset:read", "movement:read", "audit:read"));
        assertEquals(0, count("ALMACENERO", "user:manage", "role:manage", "settings:manage", "movement:reverse", "audit:read"));
        assertEquals(3, count("ALMACENERO", "custody:deliver", "custody:receive", "asset:write"));
        int all = jdbc.queryForObject("SELECT count(*) FROM permission", Integer.class);
        assertEquals(all, jdbc.queryForObject("SELECT count(*) FROM role_permission rp JOIN role r ON r.id=rp.role_id WHERE r.code='ADMIN'", Integer.class));
    }

    private int count(String role, String... perms) {
        return jdbc.queryForObject("""
            SELECT count(*) FROM role_permission rp JOIN role r ON r.id=rp.role_id JOIN permission p ON p.id=rp.permission_id
            WHERE r.code = ? AND p.code = ANY (?)""", Integer.class, role, perms);
    }
}
