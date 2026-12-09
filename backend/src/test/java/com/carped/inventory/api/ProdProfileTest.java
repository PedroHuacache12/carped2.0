package com.carped.inventory.api;

import com.carped.inventory.PostgresTestConfig;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.storage.service.FileStorage;
import com.carped.inventory.storage.service.impl.DatabaseFileStorage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import static org.junit.jupiter.api.Assertions.*;

/** Despliegue "automático" (Railway): perfil prod SIN JWT_SECRET, ADMIN_PASSWORD ni disco; solo las variables PG* de la base. */
@SpringBootTest
@ActiveProfiles("prod")
@Import(PostgresTestConfig.class)
@TestPropertySource(properties = { "PGHOST=localhost", "PGDATABASE=x", "PGUSER=x", "PGPASSWORD=x" })
class ProdProfileTest {
    @Autowired FileStorage storage;
    @Autowired JdbcTemplate jdbc;

    @Test void bootsWithoutSecretsGeneratesTheJwtKeyOnceAndStoresFilesInTheDatabase() {
        assertInstanceOf(DatabaseFileStorage.class, storage);
        String secret = jdbc.queryForObject("SELECT value FROM app_secret WHERE name = 'jwt'", String.class);
        assertTrue(secret.length() >= 48);

        byte[] a = {1, 2, 3}, b = {9, 9};
        storage.store("assets/1/prueba-" + secret.hashCode(), a);
        assertArrayEquals(a, storage.read("assets/1/prueba-" + secret.hashCode()));
        storage.store("assets/1/prueba-" + secret.hashCode(), b);                     // sobrescribe
        assertArrayEquals(b, storage.read("assets/1/prueba-" + secret.hashCode()));
        assertThrows(NotFoundException.class, () -> storage.read("assets/1/no-existe"));
    }
}
