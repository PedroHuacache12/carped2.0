package com.carped.inventory.storage.service.impl;

import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.storage.service.FileStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.List;

/** Guarda los archivos en PostgreSQL: sobreviven a cada despliegue y entran en el respaldo de la base (app.storage.type=db). */
@Service @RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.type", havingValue = "db")
public class DatabaseFileStorage implements FileStorage {
    private final JdbcTemplate jdbc;

    public void store(String key, byte[] content) {
        jdbc.update("INSERT INTO stored_file(storage_key, content) VALUES (?, ?) ON CONFLICT (storage_key) DO UPDATE SET content = EXCLUDED.content", key, content);
    }

    public byte[] read(String key) {
        List<byte[]> r = jdbc.query("SELECT content FROM stored_file WHERE storage_key = ?", (rs, i) -> rs.getBytes(1), key);
        if (r.isEmpty()) throw new NotFoundException("Archivo no encontrado");
        return r.get(0);
    }
}
