package com.carped.inventory.api;

import com.carped.inventory.PostgresTestConfig;
import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Base de las pruebas de API: PostgreSQL real, carpeta de archivos temporal y helpers de autenticación. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfig.class)
public abstract class ApiTest {
    @Autowired protected MockMvc mvc;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;

    static final java.nio.file.Path STORAGE;
    static { try { STORAGE = Files.createTempDirectory("inventory-test-files"); } catch (IOException e) { throw new RuntimeException(e); } }
    @DynamicPropertySource static void props(DynamicPropertyRegistry r) { r.add("app.storage.path", STORAGE::toString); }

    protected static final String PASSWORD = "Passw0rd!x";

    protected static String uid() { return UUID.randomUUID().toString().substring(0, 8); }

    protected String adminToken() throws Exception { return login("admin@carped.pe", "cambiar123"); }

    /** Token de un usuario de prueba con el rol dado (lo crea si no existe). */
    protected String tokenFor(String role) throws Exception {
        String email = role.toLowerCase() + "-test@carped.pe";
        jdbc.update("INSERT INTO app_user(email, username, password_hash) VALUES (?, ?, ?) ON CONFLICT (email) DO NOTHING", email, role.toLowerCase() + "-test", encoder.encode(PASSWORD));
        jdbc.update("INSERT INTO user_role SELECT u.id, r.id FROM app_user u, role r WHERE u.email = ? AND r.code = ? ON CONFLICT DO NOTHING", email, role);
        return login(email, PASSWORD);
    }

    protected String login(String email, String password) throws Exception {
        return JsonPath.read(loginRaw(email, password).andReturn().getResponse().getContentAsString(), "$.accessToken");
    }
    protected ResultActions loginRaw(String email, String password) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)));
    }

    protected ResultActions get(String token, String url) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.get(url).header("Authorization", "Bearer " + token));
    }
    protected ResultActions post(String token, String url, String json) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(json));
    }
    protected ResultActions delete(String token, String url) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.delete(url).header("Authorization", "Bearer " + token));
    }
    protected ResultActions put(String token, String url, String json) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.put(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @SuppressWarnings("unchecked")
    protected <T> T read(ResultActions r, String path) throws Exception {
        return (T) JsonPath.read(r.andReturn().getResponse().getContentAsString(), path);
    }
    protected long id(ResultActions r) throws Exception { return ((Number) read(r, "$.id")).longValue(); }

    // ---- creación rápida de datos ----
    protected long newCategory(String token) throws Exception {
        return id(post(token, "/api/v1/asset-categories", "{\"name\":\"Cat-" + uid() + "\"}"));
    }
    protected long typeId(String code) {
        return jdbc.queryForObject("SELECT id FROM location_type WHERE code = ?", Long.class, code);
    }
    protected long newLocation(String token, Long parentId, String typeCode, String name) throws Exception {
        String body = "{\"parentId\":%s,\"typeId\":%d,\"name\":\"%s\"}".formatted(parentId, typeId(typeCode), name);
        return id(post(token, "/api/v1/locations", body));
    }
    protected long newAsset(String token, long categoryId, Long locationId, String name) throws Exception {
        String body = "{\"name\":\"%s\",\"categoryId\":%d,\"locationId\":%s}".formatted(name, categoryId, locationId);
        return id(post(token, "/api/v1/assets", body));
    }
    protected long newEmployee(String token, String name) throws Exception {
        return id(post(token, "/api/v1/employees", "{\"fullName\":\"%s\",\"documentNumber\":\"%s\"}".formatted(name, String.format("4%07d", (long) (Math.random() * 1e7)))));
    }
    /** Abre una custodia directamente en BD (el servicio de entregas llega en la Fase 2). */
    protected void openCustody(long assetId, long employeeId) {
        long userId = jdbc.queryForObject("SELECT id FROM app_user WHERE email='admin@carped.pe'", Long.class);
        long doc = jdbc.queryForObject("INSERT INTO operation_document(type, number, created_by) VALUES ('ENTREGA', ?, ?) RETURNING id", Long.class, "T-" + uid(), userId);
        jdbc.update("""
            INSERT INTO custody_assignment(asset_id, employee_id, kind, status, delivery_document_id, delivered_by, accepted_at, accepted_method)
            VALUES (?, ?, 'PERMANENTE', 'ACTIVA', ?, ?, now(), 'STOREKEEPER_ON_BEHALF')""", assetId, employeeId, doc, userId);
    }
}
