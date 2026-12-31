package com.carped.inventory.api;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AuthAndUsersTest extends ApiTest {

    private String refreshBody(String t) { return "{\"refreshToken\":\"" + t + "\"}"; }

    private long newUser(String t, String first, String pat, String doc) throws Exception {
        return id(post(t, "/api/v1/users", ("{\"email\":\"%s@carped.pe\",\"password\":\"clave-larga-123\",\"roles\":[\"AUDITOR\"],\"firstName\":\"%s\",\"paternalSurname\":\"%s\",\"documentType\":\"DNI\",\"documentNumber\":\"%s\"}")
                .formatted(uid(), first, pat, doc)).andExpect(status().isCreated()));
    }

    @Test void usernameIsGeneratedUniqueAndLoginWorksByUsernameOrEmail() throws Exception {
        String t = adminToken();
        String pat = "Pérez" + uid().replaceAll("[^a-z]", "x");                       // apellido propio de esta prueba, sin choques
        String base = "j" + java.text.Normalizer.normalize(pat, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
        long a = newUser(t, "Juan", pat, "40000001"), b = newUser(t, "Julio", pat, "40000002");
        get(t, "/api/v1/users").andExpect(jsonPath("$[?(@.id==" + a + ")].username").value(base)).andExpect(jsonPath("$[?(@.id==" + b + ")].username").value(base + "2"));
        // el administrador puede fijar uno propio, pero no repetido (sin distinguir mayúsculas)
        put(t, "/api/v1/users/" + b, "{\"active\":true,\"roles\":[\"AUDITOR\"],\"username\":\"" + base + "\"}").andExpect(status().isUnprocessableEntity());
        put(t, "/api/v1/users/" + b, "{\"active\":true,\"roles\":[\"AUDITOR\"],\"username\":\"" + base + "-b\"}").andExpect(status().isOk());
        String email = jdbc.queryForObject("SELECT email FROM app_user WHERE id = ?", String.class, a);
        jdbc.update("UPDATE app_user SET must_change_password = false WHERE id = ?", a);
        loginRaw(base.toUpperCase(), "clave-larga-123").andExpect(status().isOk());            // por usuario
        loginRaw(email, "clave-larga-123").andExpect(status().isOk());                          // por correo
        loginRaw(base, "mala").andExpect(status().isUnauthorized());
        loginRaw("admin", "cambiar123").andExpect(status().isOk());                             // el admin inicial
    }

    @Test void customRolesGrantExactlyTheirPermissionsAndAreProtected() throws Exception {
        String t = adminToken();
        String name = "Rol Ñandú " + uid();
        long role = id(post(t, "/api/v1/roles", "{\"name\":\"%s\",\"permissions\":[\"asset:read\",\"report:read\"]}".formatted(name)).andExpect(status().isCreated()).andExpect(jsonPath("$.system").value(false)));
        String code = jdbc.queryForObject("SELECT code FROM role WHERE id = ?", String.class, role);
        assertTrue(code.startsWith("ROL_NANDU_"), code);
        String email = uid() + "@carped.pe";
        post(t, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"clave-larga-123\",\"roles\":[\"%s\"]}".formatted(email, code)).andExpect(status().isCreated());
        String refresh = JsonPath.read(loginRaw(email, "clave-larga-123").andReturn().getResponse().getContentAsString(), "$.refreshToken");
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(jsonPath("$.permissions.length()").value(2));

        delete(t, "/api/v1/roles/" + role).andExpect(status().isUnprocessableEntity());                 // en uso
        put(t, "/api/v1/roles/" + role, "{\"name\":\"%s\",\"permissions\":[\"asset:read\",\"asset:write\",\"report:read\"]}".formatted(name)).andExpect(status().isOk());
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content(refreshBody(refresh))).andExpect(status().isUnauthorized());   // sesiones cerradas
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(jsonPath("$.permissions.length()").value(3));

        long admin = jdbc.queryForObject("SELECT id FROM role WHERE code = 'ADMIN'", Long.class);
        put(t, "/api/v1/roles/" + admin, "{\"name\":\"X\",\"permissions\":[\"asset:read\"]}").andExpect(status().isUnprocessableEntity());   // de fábrica
        delete(t, "/api/v1/roles/" + admin).andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/roles", "{\"name\":\"Mal\",\"permissions\":[\"no:existe\"]}").andExpect(status().isUnprocessableEntity());
        post(tokenFor("AUDITOR"), "/api/v1/roles", "{\"name\":\"Otro\",\"permissions\":[\"asset:read\"]}").andExpect(status().isForbidden());
        jdbc.update("DELETE FROM user_role WHERE role_id = ?", role);
        delete(t, "/api/v1/roles/" + role).andExpect(status().isNoContent());
    }

    @Test void extraPermissionsAreAddedToTheRolesAndCanBeRemoved() throws Exception {
        String t = adminToken();
        String email = uid() + "@carped.pe";
        long u = id(post(t, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"clave-larga-123\",\"roles\":[\"AUDITOR\"],\"extraPermissions\":[\"asset:write\"]}".formatted(email)).andExpect(status().isCreated()));
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(jsonPath("$.permissions", org.hamcrest.Matchers.hasItems("asset:write", "report:read")));
        get(t, "/api/v1/users").andExpect(jsonPath("$[?(@.id==" + u + ")].extraPermissions[0]").value("asset:write"));
        put(t, "/api/v1/users/" + u, "{\"active\":true,\"roles\":[\"AUDITOR\"],\"extraPermissions\":[\"no:existe\"]}").andExpect(status().isUnprocessableEntity());
        put(t, "/api/v1/users/" + u, "{\"active\":true,\"roles\":[\"AUDITOR\"]}").andExpect(status().isOk());
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(jsonPath("$.permissions", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("asset:write"))));
    }

    @Test void aPermissionGivenByTheRoleCanBeRemovedFromOneUser() throws Exception {
        String t = adminToken();
        String email = uid() + "@carped.pe";
        long u = id(post(t, "/api/v1/users", "{\"email\":\"%s\",\"password\":\"clave-larga-123\",\"roles\":[\"AUDITOR\"],\"deniedPermissions\":[\"report:read\"]}".formatted(email)).andExpect(status().isCreated()));
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(jsonPath("$.permissions", org.hamcrest.Matchers.hasItem("asset:read")))
                .andExpect(jsonPath("$.permissions", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem("report:read"))));
        get(t, "/api/v1/users").andExpect(jsonPath("$[?(@.id==" + u + ")].deniedPermissions[0]").value("report:read"));
        put(t, "/api/v1/users/" + u, "{\"active\":true,\"roles\":[\"AUDITOR\"]}").andExpect(status().isOk());      // sin excepciones vuelve a lo del rol
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(jsonPath("$.permissions", org.hamcrest.Matchers.hasItem("report:read")));
    }

    @Test void meReturnsTheProfileDataSavedByTheAdministrator() throws Exception {
        String t = adminToken();
        String email = uid() + "@carped.pe";
        post(t, "/api/v1/users", ("{\"email\":\"%s\",\"password\":\"clave-larga-123\",\"roles\":[\"AUDITOR\"],\"firstName\":\"Ana\",\"paternalSurname\":\"Rojas\",\"documentType\":\"DNI\",\"documentNumber\":\"45000111\",\"phone\":\"912345678\",\"address\":\"Av. Lima 123\"}").formatted(email)).andExpect(status().isCreated());
        get(login(email, "clave-larga-123"), "/api/v1/auth/me").andExpect(status().isOk())
                .andExpect(jsonPath("$.documentType").value("DNI")).andExpect(jsonPath("$.documentNumber").value("45000111"))
                .andExpect(jsonPath("$.phone").value("912345678")).andExpect(jsonPath("$.address").value("Av. Lima 123"));
    }

    @Test void anyoneEditsOnlyTheirOwnContactData() throws Exception {
        String t = adminToken();
        put(t, "/api/v1/auth/me", "{\"phone\":\"987654321\",\"address\":\"Av. Lima 123\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("987654321")).andExpect(jsonPath("$.address").value("Av. Lima 123")).andExpect(jsonPath("$.username").value("admin"));
        put(t, "/api/v1/auth/me", "{\"phone\":\"123\"}").andExpect(status().isBadRequest());
        put(t, "/api/v1/auth/me", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.phone").doesNotExist());
    }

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
