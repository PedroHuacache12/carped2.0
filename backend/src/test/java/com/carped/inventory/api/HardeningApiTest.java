package com.carped.inventory.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HardeningApiTest extends ApiTest {

    @Test void repeatedWrongPasswordsLockTheAccountTemporarilyEvenForTheRightPassword() throws Exception {
        String admin = adminToken(), email = "bloqueo-" + uid() + "@carped.pe";
        post(admin, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"%s\",\"roles\":[\"AUDITOR\"]}".formatted(email, PASSWORD)).andExpect(status().isCreated());
        for (int i = 0; i < 5; i++) loginRaw(email, "mala-contraseña-" + i).andExpect(status().isUnauthorized());
        loginRaw(email, PASSWORD).andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After")).andExpect(jsonPath("$.code").value("TOO_MANY_ATTEMPTS"));
        // otra cuenta desde la misma IP no queda bloqueada por los fallos de esta
        loginRaw("admin@carped.pe", "cambiar123").andExpect(status().isOk());
    }

    @Test void temporaryPasswordForcesAChangeBeforeAnythingElse() throws Exception {
        String admin = adminToken(), email = "temporal-" + uid() + "@carped.pe";
        post(admin, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"%s\",\"roles\":[\"ALMACENERO\"]}".formatted(email, PASSWORD)).andExpect(status().isCreated());
        var first = loginRaw(email, PASSWORD).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(first, "$.accessToken"), refresh = JsonPath.read(first, "$.refreshToken");

        get(token, "/api/v1/auth/me").andExpect(status().isOk()).andExpect(jsonPath("$.mustChangePassword").value(true));
        get(token, "/api/v1/assets").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        post(token, "/api/v1/auth/change-password", "{\"currentPassword\":\"incorrecta\",\"newPassword\":\"NuevaClave-2026\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("WRONG_PASSWORD"));
        post(token, "/api/v1/auth/change-password", "{\"currentPassword\":\"%s\",\"newPassword\":\"corta\"}".formatted(PASSWORD)).andExpect(status().isBadRequest());
        post(token, "/api/v1/auth/change-password", "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(PASSWORD, PASSWORD)).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));

        var changed = post(token, "/api/v1/auth/change-password", "{\"currentPassword\":\"%s\",\"newPassword\":\"NuevaClave-2026\"}".formatted(PASSWORD)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String fresh = JsonPath.read(changed, "$.accessToken");
        get(fresh, "/api/v1/assets").andExpect(status().isOk());
        get(fresh, "/api/v1/auth/me").andExpect(jsonPath("$.mustChangePassword").value(false));
        // las sesiones anteriores quedan cerradas y la contraseña vieja ya no sirve
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType("application/json").content("{\"refreshToken\":\"" + refresh + "\"}")).andExpect(status().isUnauthorized());
        loginRaw(email, PASSWORD).andExpect(status().isUnauthorized());
        loginRaw(email, "NuevaClave-2026").andExpect(status().isOk());
    }

    @Test void adminResetMakesThePasswordTemporaryAgain() throws Exception {
        String admin = adminToken(), email = "reset-" + uid() + "@carped.pe";
        long id = id(post(admin, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"%s\",\"roles\":[\"AUDITOR\"]}".formatted(email, PASSWORD)).andExpect(status().isCreated()));
        put(admin, "/api/v1/users/" + id, "{\"active\":true,\"roles\":[\"AUDITOR\"],\"password\":\"OtraClave-12345\"}").andExpect(status().isOk());
        assertTrue(jdbc.queryForObject("SELECT must_change_password FROM app_user WHERE id=?", Boolean.class, id));
    }

    @Test void everyResponseCarriesARequestIdAndApiHeadersAreStrict() throws Exception {
        String t = adminToken();
        var res = get(t, "/api/v1/asset-categories").andExpect(status().isOk()).andExpect(header().exists("X-Request-Id"))
                .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.containsString("default-src 'none'")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff")).andReturn().getResponse();
        assertEquals(12, res.getHeader("X-Request-Id").length());
        // un error no filtra rastros internos
        String body = get(t, "/api/v1/assets/999999").andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString();
        assertFalse(body.contains("Exception") || body.contains("at com.carped"), body);
        get("token-invalido", "/api/v1/assets").andExpect(status().isUnauthorized());
    }

    @Test void auditEntriesRecordTheRequestIdForTraceability() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        String rid = jdbc.queryForObject("SELECT request_id FROM audit_log WHERE entity_type='asset_category' AND entity_id=? ORDER BY id DESC LIMIT 1", String.class, cat);
        assertNotNull(rid);
        assertEquals(12, rid.length());
    }
}
