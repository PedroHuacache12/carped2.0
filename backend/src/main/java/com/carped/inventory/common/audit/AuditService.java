package com.carped.inventory.common.audit;

import com.carped.inventory.common.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Auditoría de datos maestros: qué campo cambió, de qué a qué, quién y cuándo.
 * Escribe en la misma transacción del cambio; audit_log es de solo inserción (trigger en BD).
 */
@Service @RequiredArgsConstructor
public class AuditService {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final CurrentUser user;

    public void created(String entityType, Long id, Map<String, Object> after) {
        Map<String, Object> diff = new LinkedHashMap<>();
        after.forEach((k, v) -> { if (v != null) diff.put(k, Map.of("to", v)); });
        insert(entityType, id, "CREATE", diff);
    }

    /** Registra solo los campos que cambiaron; si nada cambió, no escribe nada. */
    public void updated(String entityType, Long id, Map<String, Object> before, Map<String, Object> after) {
        Map<String, Object> diff = new LinkedHashMap<>();
        after.forEach((k, v) -> {
            Object old = before.get(k);
            if (!Objects.equals(old, v)) {
                Map<String, Object> change = new LinkedHashMap<>();
                change.put("from", old);
                change.put("to", v);
                diff.put(k, change);
            }
        });
        if (!diff.isEmpty()) insert(entityType, id, "UPDATE", diff);
    }

    public void other(String entityType, Long id, String action, Map<String, Object> info) {
        insert(entityType, id, action, info);
    }

    private void insert(String entityType, Long id, String action, Map<String, Object> diff) {
        jdbc.update("INSERT INTO audit_log(entity_type, entity_id, action, changed_by, diff, request_id) VALUES (?, ?, ?, ?, ?::jsonb, ?)",
                entityType, id, action, actor(), json.writeValueAsString(diff), MDC.get("requestId"));
    }

    private Long actor() {
        try { return user.id(); } catch (IllegalStateException e) { return null; }   // acciones del sistema (ej. semilla)
    }
}
