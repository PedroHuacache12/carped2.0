package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthAndUsersTest extends ApiTest {

    private String refreshBody(String t) { return "{\"refreshToken\":\"" + t + "\"}"; }

    @Test void refreshTokenRotatesAndReuseKillsTheSession() throws Exception {
        var login = loginRaw("admin@carped.pe", "cambiar123").andExpect(status().isOk());
        String r1 = read(login, "$.refreshToken");

        var second = mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(refreshBody(r1))).andExpect(status().isOk());
        String r2 = read(second, "$.refreshToken");
        assertNotEquals(r1, r2);

        // reutilizar el token ya consumido = posible robo → se rechaza y se cierran todas las sesiones
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(refreshBody(r1))).andExpect(status().isUnauthorized());
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(refreshBody(r2))).andExpect(status().isUnauthorized());
    }

    @Test void logoutRevokesTheRefreshToken() throws Exception {
        String r = read(loginRaw("admin@carped.pe", "cambiar123"), "$.refreshToken");
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content(refreshBody(r))).andExpect(status().isNoContent());
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(refreshBody(r))).andExpect(status().isUnauthorized());
    }

    @Test void meReturnsRolesAndPermissionsAndRequiresAValidToken() throws Exception {
        get(adminToken(), "/api/v1/auth/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@carped.pe")).andExpect(jsonPath("$.roles[0]").value("ADMIN"))
                .andExpect(jsonPath("$.permissions[?(@ == 'user:manage')]").exists());
        mvc.perform(MockMvcRequestBuilders.get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        get(adminToken() + "x", "/api/v1/auth/me").andExpect(status().isUnauthorized());      // token alterado
        loginRaw("admin@carped.pe", "mala").andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test void garbageRefreshTokenIsRejected() throws Exception {
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(refreshBody("nope"))).andExpect(status().isUnauthorized());
    }

    @Test void permissionMatrixIsEnforcedByTheBackend() throws Exception {
        String admin = adminToken(), storekeeper = tokenFor("ALMACENERO"), auditor = tokenFor("AUDITOR");
        long cat = newCategory(admin);
        String assetJson = "{\"name\":\"Taladro\",\"categoryId\":" + cat + "}";

        post(auditor, "/api/v1/assets", assetJson).andExpect(status().isForbidden());          // auditor no escribe
        get(auditor, "/api/v1/assets").andExpect(status().isOk());                              // pero sí lee
        post(storekeeper, "/api/v1/assets", assetJson).andExpect(status().isCreated());         // almacenero escribe
        get(storekeeper, "/api/v1/users").andExpect(status().isForbidden());                    // pero no administra usuarios
        get(admin, "/api/v1/users").andExpect(status().isOk());
        get("garbage", "/api/v1/assets").andExpect(status().isUnauthorized());
    }

    @Test void adminCreatesUserWhoCanLoginThenDeactivationBlocksIt() throws Exception {
        String admin = adminToken();
        String email = "nuevo-" + uid() + "@carped.pe";
        long id = id(post(admin, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"%s\",\"roles\":[\"ALMACENERO\"]}".formatted(email, PASSWORD)).andExpect(status().isCreated()));
        loginRaw(email, PASSWORD).andExpect(status().isOk());

        put(admin, "/api/v1/users/" + id, "{\"active\":false,\"roles\":[\"ALMACENERO\"]}").andExpect(status().isOk());
        loginRaw(email, PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test void userProfileIsStoredValidatedAndDniIsUnique() throws Exception {
        String admin = adminToken();
        String dni = String.valueOf(10_000_000 + (int) (Math.random() * 89_000_000));
        String body = "{\"email\":\"%s\",\"password\":\"%s\",\"roles\":[\"ALMACENERO\"],\"firstName\":\"Ana\",\"paternalSurname\":\"Quispe\",\"maternalSurname\":\"Rojas\","
                + "\"sex\":\"F\",\"documentNumber\":\"%s\",\"phone\":\"987654321\",\"address\":\"Av. Lima 123\"}";
        long id = id(post(admin, "/api/v1/users", body.formatted("ana-" + uid() + "@carped.pe", PASSWORD, dni)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Ana Quispe Rojas")).andExpect(jsonPath("$.documentNumber").value(dni)));
        // el mismo DNI no puede tener dos usuarios
        post(admin, "/api/v1/users", body.formatted("otra-" + uid() + "@carped.pe", PASSWORD, dni)).andExpect(status().isUnprocessableEntity());
        // formatos inválidos
        post(admin, "/api/v1/users", body.formatted("x-" + uid() + "@carped.pe", PASSWORD, "123")).andExpect(status().isBadRequest());
        post(admin, "/api/v1/users", body.replace("987654321", "12ab").formatted("y-" + uid() + "@carped.pe", PASSWORD, "12345678")).andExpect(status().isBadRequest());
        // editar reemplaza los datos personales
        put(admin, "/api/v1/users/" + id, "{\"active\":true,\"roles\":[\"ALMACENERO\"],\"firstName\":\"Ana María\",\"paternalSurname\":\"Quispe\",\"sex\":\"F\",\"documentNumber\":\"" + dni + "\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Ana María Quispe")).andExpect(jsonPath("$.phone").doesNotExist());
    }

    @Test void duplicateEmailAndUnknownRoleAreRejected() throws Exception {
        String admin = adminToken();
        post(admin, "/api/v1/users", "{\"email\":\"admin@carped.pe\",\"password\":\"%s\",\"roles\":[\"ADMIN\"]}".formatted(PASSWORD))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
        post(admin, "/api/v1/users", "{\"email\":\"x-%s@carped.pe\",\"password\":\"%s\",\"roles\":[\"INEXISTENTE\"]}".formatted(uid(), PASSWORD))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("UNKNOWN_ROLE"));
        post(admin, "/api/v1/users", "{\"email\":\"no-es-correo\",\"password\":\"corta\",\"roles\":[]}").andExpect(status().isBadRequest());
    }

    @Test void adminCannotDeactivateHimself() throws Exception {
        String admin = adminToken();
        long me = jdbc.queryForObject("SELECT id FROM app_user WHERE email='admin@carped.pe'", Long.class);
        put(admin, "/api/v1/users/" + me, "{\"active\":false,\"roles\":[\"ADMIN\"]}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CANNOT_DEACTIVATE_SELF"));
    }

    @Test void userCanHaveAForeignDocument() throws Exception {
        String admin = adminToken();
        String pas = "P" + uid().toUpperCase();
        post(admin, "/api/v1/users", "{\"email\":\"ext-%s@carped.pe\",\"password\":\"%s\",\"roles\":[\"AUDITOR\"],\"firstName\":\"Mei\",\"paternalSurname\":\"Lin\",\"documentType\":\"PASAPORTE\",\"documentNumber\":\"%s\"}"
                .formatted(uid(), PASSWORD, pas)).andExpect(status().isCreated()).andExpect(jsonPath("$.documentType").value("PASAPORTE"));
        post(admin, "/api/v1/users", "{\"email\":\"ext2-%s@carped.pe\",\"password\":\"%s\",\"roles\":[\"AUDITOR\"],\"documentType\":\"PASAPORTE\",\"documentNumber\":\"%s\"}"
                .formatted(uid(), PASSWORD, pas)).andExpect(status().isUnprocessableEntity());
        post(admin, "/api/v1/users", "{\"email\":\"ext3-%s@carped.pe\",\"password\":\"%s\",\"roles\":[\"AUDITOR\"],\"documentType\":\"DNI\",\"documentNumber\":\"%s\"}"
                .formatted(uid(), PASSWORD, pas)).andExpect(status().isBadRequest());
    }
}
