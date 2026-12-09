package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ProjectWorkApiTest extends ApiTest {

    private long newProject(String t, boolean start) throws Exception {
        long p = id(post(t, "/api/v1/projects", "{\"name\":\"Obra " + uid() + "\",\"client\":\"Retail SA\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.matchesPattern("OBR-\\d{4}"))));
        if (start) put(t, "/api/v1/projects/" + p + "/status", "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        return p;
    }
    private long newWork(String t, long project, boolean start) throws Exception {
        long w = id(post(t, "/api/v1/work-orders", "{\"projectId\":%d,\"name\":\"Instalación eléctrica\"}".formatted(project)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.matchesPattern("TRB-\\d{5}"))));
        if (start) put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        return w;
    }
    private ResultActions send(String token, String url, String json) throws Exception {
        return mvc.perform(MockMvcRequestBuilders.post(url).header("Authorization", "Bearer " + token).header("Idempotency-Key", uid())
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }
    private String reqStatus(long id) { return jdbc.queryForObject("SELECT status FROM work_order_asset WHERE id=?", String.class, id); }

    @Test void projectLifecycleAndRules() throws Exception {
        String t = adminToken();
        long p = newProject(t, false);
        put(t, "/api/v1/projects/" + p + "/status", "{\"status\":\"FINISHED\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
        put(t, "/api/v1/projects/" + p + "/status", "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isOk());
        long w = newWork(t, p, true);
        put(t, "/api/v1/projects/" + p + "/status", "{\"status\":\"FINISHED\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("PROJECT_HAS_OPEN_WORK"));
        put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"FINISHED\"}").andExpect(status().isOk());
        put(t, "/api/v1/projects/" + p + "/status", "{\"status\":\"FINISHED\"}").andExpect(status().isOk());
        post(t, "/api/v1/work-orders", "{\"projectId\":%d,\"name\":\"x\"}".formatted(p)).andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("PROJECT_CLOSED"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE entity_type='project' AND entity_id=? AND action='UPDATE'", Integer.class, p) > 0 ? 1 : 0);
    }

    @Test void workOrderCannotStartBeforeItsProject() throws Exception {
        String t = adminToken();
        long p = newProject(t, false), w = newWork(t, p, false);
        put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"IN_PROGRESS\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("PROJECT_NOT_ACTIVE"));
    }

    @Test void teamIsReplacedAndInactiveEmployeesRejected() throws Exception {
        String t = adminToken();
        long w = newWork(t, newProject(t, false), false), e1 = newEmployee(t, "Uno"), e2 = newEmployee(t, "Dos");
        put(t, "/api/v1/work-orders/" + w + "/team", "{\"employeeIds\":[%d,%d]}".formatted(e1, e2)).andExpect(status().isOk()).andExpect(jsonPath("$.team.length()").value(2));
        put(t, "/api/v1/work-orders/" + w + "/team", "{\"employeeIds\":[%d]}".formatted(e2)).andExpect(jsonPath("$.team.length()").value(1));
        put(t, "/api/v1/employees/" + e1 + "/status", "{\"status\":\"INACTIVE\"}").andExpect(status().isOk());
        put(t, "/api/v1/work-orders/" + w + "/team", "{\"employeeIds\":[%d]}".formatted(e1)).andExpect(status().isUnprocessableEntity());
    }

    @Test void requestApprovalDeliveryAndReturnKeepRequestedAndAssignedInSync() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long w = newWork(t, newProject(t, true), true), emp = newEmployee(t, "Obrero"), a1 = newAsset(t, cat, alm, "Taladro");
        put(t, "/api/v1/work-orders/" + w + "/team", "{\"employeeIds\":[%d]}".formatted(emp)).andExpect(status().isOk());

        long r = id(post(t, "/api/v1/work-orders/" + w + "/requests", "{\"assetId\":%d}".formatted(a1)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("SOLICITADO")));
        post(t, "/api/v1/work-orders/" + w + "/requests", "{\"assetId\":%d}".formatted(a1)).andExpect(status().isConflict());   // duplicada activa
        post(t, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APROBADO"));
        post(t, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isUnprocessableEntity());

        long doc = id(send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"workOrderId\":%d,\"assetIds\":[%d]}".formatted(emp, w, a1)).andExpect(status().isOk()));
        assertEquals("ENTREGADO", reqStatus(r));
        get(t, "/api/v1/work-orders/" + w).andExpect(jsonPath("$.openCustodies").value(1));
        put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"FINISHED\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("WORK_HAS_OPEN_CUSTODY"));

        send(t, "/api/v1/operations/returns", "{\"items\":[{\"assetId\":%d}],\"destinationLocationId\":%d}".formatted(a1, alm)).andExpect(status().isOk());
        assertEquals("DEVUELTO", reqStatus(r));
        put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"FINISHED\"}").andExpect(status().isOk());
        assertNotNull(doc);
    }

    @Test void categoryRequestIsSplitPerDeliveredTool() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long w = newWork(t, newProject(t, true), true), emp = newEmployee(t, "Obrero"), a1 = newAsset(t, cat, alm, "Llave 1"), a2 = newAsset(t, cat, alm, "Llave 2");
        long r = id(post(t, "/api/v1/work-orders/" + w + "/requests", "{\"categoryId\":%d,\"quantity\":2}".formatted(cat)).andExpect(status().isCreated()));
        post(t, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isOk());
        send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"workOrderId\":%d,\"assetIds\":[%d]}".formatted(emp, w, a1)).andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("SELECT quantity FROM work_order_asset WHERE id=?", Integer.class, r));
        assertEquals("APROBADO", reqStatus(r));
        send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"workOrderId\":%d,\"assetIds\":[%d]}".formatted(emp, w, a2)).andExpect(status().isOk());
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM work_order_asset WHERE work_order_id=? AND status='ENTREGADO' AND asset_id IS NOT NULL", Integer.class, w));
    }

    @Test void deliveryAgainstWorkRespectsTeamAndOpenState() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long w = newWork(t, newProject(t, true), true), member = newEmployee(t, "Miembro"), outsider = newEmployee(t, "Ajeno"), a1 = newAsset(t, cat, alm, "Sierra");
        put(t, "/api/v1/work-orders/" + w + "/team", "{\"employeeIds\":[%d]}".formatted(member)).andExpect(status().isOk());
        send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"workOrderId\":%d,\"assetIds\":[%d]}".formatted(outsider, w, a1))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("WORKER_NOT_ON_JOB"));
        put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"SUSPENDED\"}").andExpect(status().isOk());
        send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"workOrderId\":%d,\"assetIds\":[%d]}".formatted(member, w, a1))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("WORK_CLOSED"));
    }

    @Test void reversingDeliveryRestoresTheRequestToApproved() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long w = newWork(t, newProject(t, true), true), emp = newEmployee(t, "Obrero"), a1 = newAsset(t, cat, alm, "Nivel");
        long r = id(post(t, "/api/v1/work-orders/" + w + "/requests", "{\"assetId\":%d}".formatted(a1)).andExpect(status().isCreated()));
        post(t, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isOk());
        long doc = id(send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"workOrderId\":%d,\"assetIds\":[%d]}".formatted(emp, w, a1)).andExpect(status().isOk()));
        send(t, "/api/v1/operations/" + doc + "/reverse", "{\"reason\":\"error\"}").andExpect(status().isOk());
        assertEquals("APROBADO", reqStatus(r));
    }

    @Test void closingAWorkOrderCancelsItsPendingRequests() throws Exception {
        String t = adminToken(); long cat = newCategory(t);
        long w = newWork(t, newProject(t, true), true);
        long r = id(post(t, "/api/v1/work-orders/" + w + "/requests", "{\"categoryId\":%d}".formatted(cat)).andExpect(status().isCreated()));
        put(t, "/api/v1/work-orders/" + w + "/status", "{\"status\":\"CANCELLED\"}").andExpect(status().isOk());
        assertEquals("CANCELADO", reqStatus(r));
        post(t, "/api/v1/work-orders/" + w + "/requests", "{\"categoryId\":%d}".formatted(cat)).andExpect(status().isUnprocessableEntity());
    }

    @Test void requestNeedsExactlyOneTarget_andUnavailableAssetCannotBeApproved() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long w = newWork(t, newProject(t, true), true), a1 = newAsset(t, cat, alm, "Ocupada"), emp = newEmployee(t, "X");
        post(t, "/api/v1/work-orders/" + w + "/requests", "{}").andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/work-orders/" + w + "/requests", "{\"assetId\":%d,\"categoryId\":%d}".formatted(a1, cat)).andExpect(status().isUnprocessableEntity());
        long r = id(post(t, "/api/v1/work-orders/" + w + "/requests", "{\"assetId\":%d}".formatted(a1)).andExpect(status().isCreated()));
        send(t, "/api/v1/operations/deliveries", "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, a1)).andExpect(status().isOk());
        post(t, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("ASSET_NOT_AVAILABLE"));
        post(t, "/api/v1/work-order-requests/" + r + "/reject", "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECHAZADO"));
    }

    @Test void permissions() throws Exception {
        String admin = adminToken(), alm = tokenFor("ALMACENERO"), aud = tokenFor("AUDITOR");
        long p = newProject(admin, true), w = newWork(admin, p, true);
        post(alm, "/api/v1/projects", "{\"name\":\"x\"}").andExpect(status().isForbidden());
        post(alm, "/api/v1/work-orders", "{\"projectId\":%d,\"name\":\"x\"}".formatted(p)).andExpect(status().isForbidden());
        get(aud, "/api/v1/projects").andExpect(status().isOk());
        get(aud, "/api/v1/work-orders/" + w).andExpect(status().isOk());
        long cat = newCategory(admin);
        post(aud, "/api/v1/work-orders/" + w + "/requests", "{\"categoryId\":%d}".formatted(cat)).andExpect(status().isForbidden());
        long r = id(post(alm, "/api/v1/work-orders/" + w + "/requests", "{\"categoryId\":%d}".formatted(cat)).andExpect(status().isCreated()));
        post(aud, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isForbidden());
        post(alm, "/api/v1/work-order-requests/" + r + "/approve", "").andExpect(status().isOk());
    }
}
