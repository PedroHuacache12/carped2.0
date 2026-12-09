package com.carped.inventory.common.config;

import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.security.SecureRandom;
import java.util.Base64;

/** Secreto generado al azar la primera vez y guardado en la base (tabla app_secret). Seguro con varias instancias: gana la primera inserción. */
final class StoredSecret {
    private StoredSecret() {}

    static String getOrCreate(DataSource ds, String name) {
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        jdbc.update("INSERT INTO app_secret(name, value) VALUES (?, ?) ON CONFLICT (name) DO NOTHING", name, Base64.getEncoder().encodeToString(bytes));
        return jdbc.queryForObject("SELECT value FROM app_secret WHERE name = ?", String.class, name);
    }
}
