package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class EmployeeApiTest extends ApiTest {

    @Test void codeIsAssignedAutomaticallyAndDocumentIsMaskedWithoutPermission() throws Exception {
        String admin = adminToken(), storekeeper = tokenFor("ALMACENERO");
        long id = id(post(admin, "/api/v1/employees", "{\"fullName\":\"Juan Pérez\",\"documentNumber\":\"45678912\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.matchesPattern("TRA-\\d{4,}"))));

        get(admin, "/api/v1/employees/" + id).andExpect(jsonPath("$.documentNumber").value("45678912"));
        get(storekeeper, "/api/v1/employees/" + id).andExpect(jsonPath("$.documentNumber").value("****8912"));
    }

    @Test void userWithoutWritePermissionCannotEditAndOmittingDocumentKeepsIt() throws Exception {
        String admin = adminToken();
        long id = newEmployee(admin, "Pedro Ruiz");
        String before = jdbc.queryForObject("SELECT document_number FROM employee WHERE id=?", String.class, id);
        // el almacenero tiene employee:read pero no employee:write
        put(tokenFor("ALMACENERO"), "/api/v1/employees/" + id, "{\"fullName\":\"Pedro Ruiz\",\"documentNumber\":\"11111111\"}").andExpect(status().isForbidden());
        assertEquals(before, jdbc.queryForObject("SELECT document_number FROM employee WHERE id=?", String.class, id));
        // omitir el documento (null) lo deja intacto
        put(admin, "/api/v1/employees/" + id, "{\"fullName\":\"Pedro A. Ruiz\"}").andExpect(status().isOk());
        assertEquals(before, jdbc.queryForObject("SELECT document_number FROM employee WHERE id=?", String.class, id));
    }

    @Test void auditLogRecordsWhoChangedWhatWithoutStoringTheFullDocument() throws Exception {
        String admin = adminToken();
        long id = newEmployee(admin, "Ana Torres");
        put(admin, "/api/v1/employees/" + id, "{\"fullName\":\"Ana Torres Díaz\",\"jobTitle\":\"Electricista\"}").andExpect(status().isOk());

        var rows = jdbc.queryForList("SELECT action, diff::text AS diff, changed_by FROM audit_log WHERE entity_type='employee' AND entity_id=? ORDER BY id", id);
        assertEquals(2, rows.size());
        assertEquals("UPDATE", rows.get(1).get("action"));
        String diff = rows.get(1).get("diff").toString();
        assertTrue(diff.contains("Electricista") && diff.contains("fullName"), diff);
        assertNotNull(rows.get(1).get("changed_by"));
        assertTrue(rows.get(0).get("diff").toString().contains("****"), "el documento debe quedar enmascarado en la auditoría");
    }

    @Test void inactiveEmployeeKeepsHistoryAndCannotBeDeactivatedWithOpenCustody() throws Exception {
        String admin = adminToken();
        long cat = newCategory(admin), emp = newEmployee(admin, "Luis Vega"), asset = newAsset(admin, cat, null, "Amoladora");
        openCustody(asset, emp);

        put(admin, "/api/v1/employees/" + emp + "/status", "{\"status\":\"INACTIVE\"}")
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("EMPLOYEE_HAS_OPEN_CUSTODY"));

        long free = newEmployee(admin, "Mario Sin Herramientas");
        put(admin, "/api/v1/employees/" + free + "/status", "{\"status\":\"INACTIVE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INACTIVE")).andExpect(jsonPath("$.leftOn").exists());
        get(admin, "/api/v1/employees/" + free).andExpect(status().isOk());      // el registro sigue ahí
    }

    @Test void searchFiltersByNameAndStatusAndPaginates() throws Exception {
        String admin = adminToken();
        String marker = "Zzq" + uid();
        newEmployee(admin, marker + " Uno"); newEmployee(admin, marker + " Dos");
        get(admin, "/api/v1/employees?q=" + marker).andExpect(jsonPath("$.total").value(2));
        get(admin, "/api/v1/employees?q=" + marker + "&size=1").andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.totalPages").value(2));
        get(admin, "/api/v1/employees?q=" + marker + "&status=INACTIVE").andExpect(jsonPath("$.total").value(0));
    }

    @Test void blankNameIsRejected() throws Exception {
        post(adminToken(), "/api/v1/employees", "{\"fullName\":\"  \"}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test void employeeProfileComposesFullNameAndValidatesFormats() throws Exception {
        String admin = adminToken();
        String dni = String.format("5%07d", (long) (Math.random() * 1e7));
        long id = id(post(admin, "/api/v1/employees", ("{\"firstName\":\"Luis\",\"paternalSurname\":\"Mamani\",\"maternalSurname\":\"Quispe\",\"sex\":\"M\","
                + "\"documentNumber\":\"%s\",\"phone\":\"912345678\",\"email\":\"luis@correo.pe\",\"address\":\"Jr. Cusco 45\"}").formatted(dni))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.fullName").value("Luis Mamani Quispe"))
                .andExpect(jsonPath("$.sex").value("M")).andExpect(jsonPath("$.address").value("Jr. Cusco 45")));
        get(admin, "/api/v1/employees/" + id).andExpect(jsonPath("$.paternalSurname").value("Mamani")).andExpect(jsonPath("$.email").value("luis@correo.pe"));
        post(admin, "/api/v1/employees", "{\"firstName\":\"Sin Apellido\"}").andExpect(status().isBadRequest());
        post(admin, "/api/v1/employees", "{\"fullName\":\"Ok\",\"documentNumber\":\"123\"}").andExpect(status().isBadRequest());
        post(admin, "/api/v1/employees", "{\"fullName\":\"Ok\",\"phone\":\"12\"}").andExpect(status().isBadRequest());
        post(admin, "/api/v1/employees", "{\"fullName\":\"Ok\",\"email\":\"no-es-correo\"}").andExpect(status().isBadRequest());
    }

    @Test void documentTypeSetsTheFormatAndUniquenessIsPerType() throws Exception {
        String admin = adminToken();
        String ce = "CE" + uid().toUpperCase() + "1";            // 11 caracteres alfanuméricos
        String body = "{\"firstName\":\"Carlos\",\"paternalSurname\":\"Rojas\",\"documentType\":\"%s\",\"documentNumber\":\"%s\"}";
        long id = id(post(admin, "/api/v1/employees", body.formatted("CE", ce.toLowerCase())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentType").value("CE")).andExpect(jsonPath("$.documentNumber").value(ce)));   // se guarda en mayúsculas
        post(admin, "/api/v1/employees", body.formatted("CE", ce)).andExpect(status().isConflict());                   // mismo tipo y número
        post(admin, "/api/v1/employees", body.formatted("PASAPORTE", ce)).andExpect(status().isCreated());              // otro tipo: es otro documento
        post(admin, "/api/v1/employees", body.formatted("DNI", "ABC12345")).andExpect(status().isBadRequest());         // un DNI son 8 dígitos
        post(admin, "/api/v1/employees", body.formatted("CE", "123")).andExpect(status().isBadRequest());
        post(admin, "/api/v1/employees", body.formatted("LICENCIA", "12345678")).andExpect(status().isBadRequest());
        assertTrue(id > 0);
    }
}
