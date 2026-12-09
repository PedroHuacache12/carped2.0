package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class QualityApiTest extends ApiTest {

    private ResultActions op(String t, String url, String json) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(url).header("Authorization", "Bearer " + t).header("Idempotency-Key", uid())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
    private String lifecycle(String t, long asset) throws Exception { return read(get(t, "/api/v1/assets/" + asset), "$.lifecycleStatus"); }
    private int movements(long asset, String type) { return jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type=?", Integer.class, asset, type); }
    private long deliver(String t, long emp, long asset) throws Exception {
        return id(op(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, asset)).andExpect(status().isOk()));
    }

    @Test void damageReportBlocksTheAssetKeepsCustodianAndRequiresEvaluation() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Taladro"), emp = newEmployee(t, "Custodio");
        deliver(t, emp, a);
        long inc = id(post(t, "/api/v1/incidents", "{\"assetId\":%d,\"type\":\"DANO\",\"description\":\"Se cayó del andamio\"}".formatted(a))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("ABIERTO")).andExpect(jsonPath("$.employeeName").value("Custodio")));
        assertEquals("FUERA_DE_SERVICIO", lifecycle(t, a));
        assertEquals(1, movements(a, "DANO"));
        post(t, "/api/v1/incidents", "{\"assetId\":%d,\"type\":\"DANO\",\"description\":\"otra vez\"}".formatted(a)).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INCIDENT_OPEN"));
        // aún en manos del trabajador: no se puede mandar a mantenimiento sin devolverla
        post(t, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"MANTENIMIENTO\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("ASSET_IN_CUSTODY"));
        op(t, "/api/v1/operations/returns", "{\"items\":[{\"assetId\":%d}],\"destinationLocationId\":%d}".formatted(a, loc)).andExpect(status().isOk());
        post(t, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"MANTENIMIENTO\",\"notes\":\"Cambiar mandril\"}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CERRADO"));
        assertEquals("EN_MANTENIMIENTO", lifecycle(t, a));
        assertEquals(1, movements(a, "INSPECCION")); assertEquals(1, movements(a, "MANTENIMIENTO_INICIO"));
        post(t, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"APTO\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INCIDENT_CLOSED"));
    }

    @Test void maintenanceCycleReturnsToServiceAndCannotBeDeliveredMeanwhile() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Amoladora"), emp = newEmployee(t, "X");
        long m = id(post(t, "/api/v1/maintenance", "{\"assetId\":%d,\"kind\":\"PREVENTIVO\",\"description\":\"Revisión anual\",\"vendor\":\"Taller Pérez\"}".formatted(a)).andExpect(status().isCreated()));
        assertEquals("EN_MANTENIMIENTO", lifecycle(t, a));
        op(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, a)).andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/maintenance", "{\"assetId\":%d,\"kind\":\"PREVENTIVO\",\"description\":\"otra\"}".formatted(a)).andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/maintenance/" + m + "/finish", "{\"operational\":true,\"resultCondition\":\"EXCELENTE\",\"cost\":85.50}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINALIZADA")).andExpect(jsonPath("$.cost").value(85.5));
        assertEquals("ACTIVO", lifecycle(t, a));
        assertEquals("EXCELENTE", read(get(t, "/api/v1/assets/" + a), "$.physicalCondition"));
        deliver(t, emp, a);
        post(t, "/api/v1/maintenance/" + m + "/finish", "{\"operational\":true}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("MAINTENANCE_CLOSED"));
    }

    @Test void maintenanceNotRepairableAndCancelRestorePriorState() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Sierra"), b = newAsset(t, cat, loc, "Lijadora");
        long m1 = id(post(t, "/api/v1/maintenance", "{\"assetId\":%d,\"kind\":\"CORRECTIVO\",\"description\":\"Falla\"}".formatted(a)).andExpect(status().isCreated()));
        post(t, "/api/v1/maintenance/" + m1 + "/finish", "{\"operational\":false}").andExpect(status().isOk());
        assertEquals("FUERA_DE_SERVICIO", lifecycle(t, a));
        long m2 = id(post(t, "/api/v1/maintenance", "{\"assetId\":%d,\"kind\":\"PREVENTIVO\",\"description\":\"Revisión\"}".formatted(b)).andExpect(status().isCreated()));
        post(t, "/api/v1/maintenance/" + m2 + "/cancel", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELADA"));
        assertEquals("ACTIVO", lifecycle(t, b));
    }

    @Test void damagedReturnOpensAnIncident_andReversingTheReturnVoidsIt() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Rotomartillo"), emp = newEmployee(t, "Dev");
        deliver(t, emp, a);
        long ret = id(op(t, "/api/v1/operations/returns", "{\"items\":[{\"assetId\":%d,\"physicalCondition\":\"DANADO\",\"notes\":\"No enciende\"}],\"destinationLocationId\":%d}".formatted(a, loc)).andExpect(status().isOk()));
        get(t, "/api/v1/incidents?status=ABIERTO&assetId=" + a).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].employeeName").value("Dev"));
        op(t, "/api/v1/operations/" + ret + "/reverse", "{\"reason\":\"error\"}").andExpect(status().isOk());
        get(t, "/api/v1/incidents?status=ABIERTO&assetId=" + a).andExpect(jsonPath("$.total").value(0));
        get(t, "/api/v1/incidents?status=CERRADO&assetId=" + a).andExpect(jsonPath("$.items[0].decision").value("ANULADO"));
    }

    @Test void lossClosesCustodyKeepingLastCustodianAndFindingRestoresAfterInspection() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Nivel láser"), emp = newEmployee(t, "Perdedor");
        deliver(t, emp, a);
        long inc = id(post(t, "/api/v1/incidents", "{\"assetId\":%d,\"type\":\"PERDIDA\",\"description\":\"No apareció tras la obra\"}".formatted(a)).andExpect(status().isCreated()));
        assertEquals("PERDIDO", lifecycle(t, a));
        get(t, "/api/v1/assets/" + a).andExpect(jsonPath("$.locationId").doesNotExist()).andExpect(jsonPath("$.operationalStatus").value("PERDIDO"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE asset_id=? AND status='CERRADA' AND closed_reason='PERDIDA'", Integer.class, a));
        assertEquals(emp, jdbc.queryForObject("SELECT employee_id FROM incident WHERE id=?", Long.class, inc));
        op(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, a)).andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"HALLAZGO\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("LOCATION_REQUIRED"));
        post(t, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"APTO\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INVALID_DECISION"));
        post(t, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"HALLAZGO\",\"locationId\":%d,\"conditionFound\":\"REGULAR\"}".formatted(loc)).andExpect(status().isOk());
        assertEquals("ACTIVO", lifecycle(t, a));
        assertEquals(loc, ((Number) read(get(t, "/api/v1/assets/" + a), "$.locationId")).longValue());
        assertEquals(1, movements(a, "HALLAZGO")); assertEquals(1, movements(a, "PERDIDA"));
    }

    @Test void retirementIsAdminOnlyBlocksEverythingAfterwards() throws Exception {
        String admin = adminToken(), alm = tokenFor("ALMACENERO");
        long cat = newCategory(admin); long loc = newLocation(admin, null, "ALMACEN", "A-" + uid());
        long a = newAsset(admin, cat, loc, "Vieja"), emp = newEmployee(admin, "X");
        post(alm, "/api/v1/assets/" + a + "/retire", "{\"reason\":\"obsoleta\"}").andExpect(status().isForbidden());
        post(admin, "/api/v1/assets/" + a + "/retire", "{\"reason\":\"obsoleta\"}").andExpect(status().isNoContent());
        assertEquals("BAJA", lifecycle(admin, a));
        assertEquals(1, movements(a, "BAJA"));
        op(admin, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, a)).andExpect(status().isUnprocessableEntity());
        post(admin, "/api/v1/assets/" + a + "/retire", "{\"reason\":\"otra\"}").andExpect(status().isUnprocessableEntity());
        post(admin, "/api/v1/inspections", "{\"assetId\":%d,\"result\":\"APTO\",\"conditionFound\":\"BUENO\"}".formatted(a)).andExpect(status().isUnprocessableEntity());
        // un incidente con decisión BAJA también exige permiso de baja
        long b = newAsset(admin, cat, loc, "Rota");
        long inc = id(post(alm, "/api/v1/incidents", "{\"assetId\":%d,\"type\":\"DANO\",\"description\":\"irrecuperable\"}".formatted(b)).andExpect(status().isCreated()));
        post(alm, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"BAJA\"}").andExpect(status().isForbidden());
        post(admin, "/api/v1/incidents/" + inc + "/evaluate", "{\"decision\":\"BAJA\",\"notes\":\"sin reparación\"}").andExpect(status().isOk());
        assertEquals("BAJA", lifecycle(admin, b));
    }

    @Test void standaloneInspectionRecordsConditionAndNoAptoBlocksTheTool() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Compresora");
        post(t, "/api/v1/inspections", "{\"assetId\":%d,\"result\":\"APTO\",\"conditionFound\":\"REGULAR\",\"notes\":\"desgaste\"}".formatted(a)).andExpect(status().isCreated());
        assertEquals("REGULAR", read(get(t, "/api/v1/assets/" + a), "$.physicalCondition"));
        assertEquals("ACTIVO", lifecycle(t, a));
        post(t, "/api/v1/inspections", "{\"assetId\":%d,\"result\":\"NO_APTO\",\"conditionFound\":\"DANADO\"}".formatted(a)).andExpect(status().isCreated());
        assertEquals("FUERA_DE_SERVICIO", lifecycle(t, a));
        get(t, "/api/v1/inspections?assetId=" + a).andExpect(jsonPath("$.total").value(2));
        get(t, "/api/v1/assets/" + a + "/timeline").andExpect(jsonPath("$[?(@.type=='INSPECCION')]").exists());
    }

    @Test void permissions() throws Exception {
        String alm = tokenFor("ALMACENERO"), aud = tokenFor("AUDITOR"), admin = adminToken();
        long cat = newCategory(admin); long loc = newLocation(admin, null, "ALMACEN", "A-" + uid()); long a = newAsset(admin, cat, loc, "X");
        post(aud, "/api/v1/incidents", "{\"assetId\":%d,\"type\":\"DANO\",\"description\":\"x\"}".formatted(a)).andExpect(status().isForbidden());
        post(aud, "/api/v1/maintenance", "{\"assetId\":%d,\"kind\":\"PREVENTIVO\",\"description\":\"x\"}".formatted(a)).andExpect(status().isForbidden());
        post(aud, "/api/v1/inspections", "{\"assetId\":%d,\"result\":\"APTO\",\"conditionFound\":\"BUENO\"}".formatted(a)).andExpect(status().isForbidden());
        get(aud, "/api/v1/incidents").andExpect(status().isOk());
        get(aud, "/api/v1/maintenance").andExpect(status().isOk());
        post(alm, "/api/v1/maintenance", "{\"assetId\":%d,\"kind\":\"PREVENTIVO\",\"description\":\"x\"}".formatted(a)).andExpect(status().isCreated());
    }
}
