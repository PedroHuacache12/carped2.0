package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.http.MediaType;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CustodyApiTest extends ApiTest {

    private ResultActions send(String token, String url, String key, String json) throws Exception {
        var b = MockMvcRequestBuilders.post(url).header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON).content(json);
        if (key != null) b.header("Idempotency-Key", key);
        return mvc.perform(b);
    }
    private ResultActions deliver(String t, long emp, String assetIds, String extra) throws Exception {
        return send(t, "/api/v1/operations/deliveries", uid(), "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":%s%s}".formatted(emp, assetIds, extra));
    }
    private String opStatus(String t, long asset) throws Exception { return read(get(t, "/api/v1/assets/" + asset), "$.operationalStatus"); }
    private Number loc(String t, long asset) throws Exception { return read(get(t, "/api/v1/assets/" + asset), "$.locationId"); }

    @Test void deliverThenReturnCycleUpdatesStateLedgerAndCustody() throws Exception {
        String t = adminToken(); long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "A-" + uid()), obra = newLocation(t, null, "ALMACEN", "O-" + uid());
        long a1 = newAsset(t, cat, alm, "Taladro"), a2 = newAsset(t, cat, alm, "Amoladora"), emp = newEmployee(t, "Juan Perez");

        var r = deliver(t, emp, "[" + a1 + "," + a2 + "]", ",\"destinationLocationId\":" + obra).andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(org.hamcrest.Matchers.matchesPattern("ENT-\\d{4}-\\d{6}")))
                .andExpect(jsonPath("$.lines.length()").value(2)).andExpect(jsonPath("$.replayed").value(false));
        long doc = id(r);
        assertEquals("ASIGNADO", opStatus(t, a1));
        assertEquals((int) obra, loc(t, a1).intValue());
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE delivery_document_id=? AND status='ACTIVA'", Integer.class, doc));

        send(t, "/api/v1/operations/returns", uid(), """
            {"items":[{"assetId":%d},{"assetId":%d,"physicalCondition":"REGULAR"}],"destinationLocationId":%d}""".formatted(a1, a2, alm)).andExpect(status().isOk());
        assertEquals("DISPONIBLE", opStatus(t, a1));
        assertEquals((int) alm, loc(t, a2).intValue());
        assertEquals("REGULAR", read(get(t, "/api/v1/assets/" + a2), "$.physicalCondition"));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE status='CERRADA' AND asset_id IN (?,?) AND closed_reason='DEVUELTA'", Integer.class, a1, a2));
        get(t, "/api/v1/custodies?employeeId=" + emp).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
    }

    @Test void batchIsAtomicIfAnyAssetIsAlreadyAssigned() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Martillo"), a2 = newAsset(t, cat, alm, "Nivel");
        long e1 = newEmployee(t, "Ana"), e2 = newEmployee(t, "Luis");
        deliver(t, e1, "[" + a2 + "]", "").andExpect(status().isOk());

        deliver(t, e2, "[" + a1 + "," + a2 + "]", "").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ASSET_ALREADY_ASSIGNED")).andExpect(jsonPath("$.failures.length()").value(1));
        assertEquals("DISPONIBLE", opStatus(t, a1));   // a1 no quedó asignada: todo o nada
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE asset_id=?", Integer.class, a1));
    }

    @Test void sameIdempotencyKeyReplaysAndDoesNotDuplicate_missingKeyIsRejected() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Llave"), emp = newEmployee(t, "Rosa");
        String body = "{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, a1), key = "k-" + uid();
        long doc = id(send(t, "/api/v1/operations/deliveries", key, body).andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(false)));
        var again = send(t, "/api/v1/operations/deliveries", key, body).andExpect(status().isOk()).andExpect(jsonPath("$.replayed").value(true));
        assertEquals(doc, id(again));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE asset_id=?", Integer.class, a1));
        send(t, "/api/v1/operations/deliveries", null, body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MISSING_HEADER"));
    }

    @Test void pendingDeliveryReservesTheAssetUntilConfirmed() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Escalera"), emp = newEmployee(t, "Mario"), other = newEmployee(t, "Otro");
        long doc = id(deliver(t, emp, "[" + a1 + "]", ",\"confirmNow\":false").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDIENTE_CONFIRMACION")));
        assertEquals("ASIGNADO", opStatus(t, a1));
        deliver(t, other, "[" + a1 + "]", "").andExpect(status().isConflict());
        send(t, "/api/v1/operations/%d/confirm".formatted(doc), null, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMADO"));
        assertEquals("ACTIVA", jdbc.queryForObject("SELECT status FROM custody_assignment WHERE asset_id=?", String.class, a1));
        send(t, "/api/v1/operations/%d/confirm".formatted(doc), null, "{}").andExpect(status().isUnprocessableEntity());
    }

    @Test void temporalLoanNeedsAWorkOrderOrReason() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Taladro"), emp = newEmployee(t, "Eva");
        send(t, "/api/v1/operations/deliveries", uid(), "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"assetIds\":[%d]}".formatted(emp, a1))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("WORK_REQUIRED"));
        send(t, "/api/v1/operations/deliveries", uid(), "{\"employeeId\":%d,\"kind\":\"TEMPORAL\",\"noWorkReason\":\"Préstamo de prueba\",\"assetIds\":[%d]}".formatted(emp, a1))
                .andExpect(status().isOk());
    }

    @Test void damagedReturnTakesAssetOutOfService_andItCannotBeDeliveredAgain() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Rotomartillo"), emp = newEmployee(t, "Pedro");
        deliver(t, emp, "[" + a1 + "]", "").andExpect(status().isOk());
        send(t, "/api/v1/operations/returns", uid(), "{\"items\":[{\"assetId\":%d,\"physicalCondition\":\"DANADO\"}],\"destinationLocationId\":%d}".formatted(a1, alm)).andExpect(status().isOk());
        assertEquals("FUERA_DE_SERVICIO", read(get(t, "/api/v1/assets/" + a1), "$.lifecycleStatus"));
        deliver(t, emp, "[" + a1 + "]", "").andExpect(status().isUnprocessableEntity());
    }

    @Test void returningSomethingNotAssignedIsRejected() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Cinta");
        send(t, "/api/v1/operations/returns", uid(), "{\"items\":[{\"assetId\":%d}],\"destinationLocationId\":%d}".formatted(a1, alm))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("ASSET_NOT_ASSIGNED"));
    }

    @Test void custodyTransferMovesResponsibilityKeepingHistory() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Soldadora"), e1 = newEmployee(t, "Uno"), e2 = newEmployee(t, "Dos");
        deliver(t, e1, "[" + a1 + "]", "").andExpect(status().isOk());
        send(t, "/api/v1/operations/custody-transfers", uid(), "{\"assetIds\":[%d],\"toEmployeeId\":%d,\"fromEmployeeId\":%d,\"reason\":\"Cambio de cuadrilla\"}".formatted(a1, e2, e1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.number").value(org.hamcrest.Matchers.startsWith("TRC-")));
        assertEquals("Dos", read(get(t, "/api/v1/assets/" + a1), "$.custodianName"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE asset_id=? AND status='CERRADA' AND closed_reason='TRANSFERIDA'", Integer.class, a1));
        send(t, "/api/v1/operations/custody-transfers", uid(), "{\"assetIds\":[%d],\"toEmployeeId\":%d,\"reason\":\"x\"}".formatted(a1, e2))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAME_CUSTODIAN"));
    }

    @Test void locationTransferDirectAndInTransit() throws Exception {
        String t = adminToken(); long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "A-" + uid()), obra = newLocation(t, null, "ALMACEN", "O-" + uid());
        long a1 = newAsset(t, cat, alm, "Compresora"), a2 = newAsset(t, cat, alm, "Generador");
        send(t, "/api/v1/operations/location-transfers", uid(), "{\"assetIds\":[%d],\"toLocationId\":%d}".formatted(a1, obra)).andExpect(status().isOk());
        assertEquals((int) obra, loc(t, a1).intValue());
        send(t, "/api/v1/operations/location-transfers", uid(), "{\"assetIds\":[%d],\"toLocationId\":%d}".formatted(a1, obra))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAME_LOCATION"));

        long doc = id(send(t, "/api/v1/operations/location-transfers", uid(), "{\"assetIds\":[%d],\"toLocationId\":%d,\"mode\":\"IN_TRANSIT\"}".formatted(a2, obra))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PENDIENTE_CONFIRMACION")));
        assertEquals((int) alm, loc(t, a2).intValue());   // aún no llegó
        deliver(t, newEmployee(t, "X"), "[" + a2 + "]", "").andExpect(status().isUnprocessableEntity());   // en tránsito no se entrega
        send(t, "/api/v1/operations/%d/receive".formatted(doc), null, "").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMADO"));
        assertEquals((int) obra, loc(t, a2).intValue());
    }

    @Test void reversalRestoresStateWithoutEditingHistoryAndIsBlockedByNewerMovements() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Lijadora"), emp = newEmployee(t, "Rev");
        long doc = id(deliver(t, emp, "[" + a1 + "]", "").andExpect(status().isOk()));
        send(t, "/api/v1/operations/%d/reverse".formatted(doc), uid(), "{\"reason\":\"Se entregó a la persona equivocada\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("AJUSTE")).andExpect(jsonPath("$.lines[0].movementType").value("REVERSION"));
        assertEquals("DISPONIBLE", opStatus(t, a1));
        assertEquals("ANULADO", jdbc.queryForObject("SELECT status FROM operation_document WHERE id=?", String.class, doc));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type IN ('ENTREGA','REVERSION')", Integer.class, a1));
        send(t, "/api/v1/operations/%d/reverse".formatted(doc), uid(), "{\"reason\":\"otra vez\"}").andExpect(status().isUnprocessableEntity());

        long doc2 = id(deliver(t, emp, "[" + a1 + "]", "").andExpect(status().isOk()));
        send(t, "/api/v1/operations/returns", uid(), "{\"items\":[{\"assetId\":%d}],\"destinationLocationId\":%d}".formatted(a1, alm)).andExpect(status().isOk());
        send(t, "/api/v1/operations/%d/reverse".formatted(doc2), uid(), "{\"reason\":\"tarde\"}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("NEWER_MOVEMENTS"));
    }

    @Test void reversingAReturnReopensTheCustody() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Pulidora"), emp = newEmployee(t, "Dev");
        deliver(t, emp, "[" + a1 + "]", "").andExpect(status().isOk());
        long ret = id(send(t, "/api/v1/operations/returns", uid(), "{\"items\":[{\"assetId\":%d,\"physicalCondition\":\"DANADO\"}],\"destinationLocationId\":%d}".formatted(a1, alm)).andExpect(status().isOk()));
        send(t, "/api/v1/operations/%d/reverse".formatted(ret), uid(), "{\"reason\":\"Se devolvió por error\"}").andExpect(status().isOk());
        assertEquals("ASIGNADO", opStatus(t, a1));
        assertEquals("BUENO", read(get(t, "/api/v1/assets/" + a1), "$.physicalCondition"));
        assertEquals("ACTIVO", read(get(t, "/api/v1/assets/" + a1), "$.lifecycleStatus"));
    }

    @Test void concurrentDeliveriesOfTheSameAssetProduceExactlyOneWinner() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Taladro disputado");
        int n = 8; List<Long> emps = new ArrayList<>();
        for (int i = 0; i < n; i++) emps.add(newEmployee(t, "Racer " + i));
        ExecutorService pool = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger ok = new AtomicInteger(), conflict = new AtomicInteger();
        List<Future<?>> fs = new ArrayList<>();
        for (long e : emps) fs.add(pool.submit(() -> {
            go.await();
            int s = deliver(t, e, "[" + a1 + "]", "").andReturn().getResponse().getStatus();
            if (s == 200) ok.incrementAndGet(); else if (s == 409) conflict.incrementAndGet();
            return null;
        }));
        go.countDown();
        for (Future<?> f : fs) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();
        assertEquals(1, ok.get()); assertEquals(n - 1, conflict.get());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM custody_assignment WHERE asset_id=? AND status IN ('ACTIVA','PENDIENTE_CONFIRMACION')", Integer.class, a1));
    }

    @Test void receiptPdfAndListings() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long alm = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, alm, "Taladro"), emp = newEmployee(t, "Pdf");
        long doc = id(deliver(t, emp, "[" + a1 + "]", ",\"expectedReturnAt\":\"2020-01-01T00:00:00Z\"").andExpect(status().isOk()));
        var res = get(t, "/api/v1/operations/" + doc + "/receipt").andExpect(status().isOk()).andExpect(content().contentType("application/pdf")).andReturn().getResponse();
        assertTrue(new String(res.getContentAsByteArray(), 0, 4).startsWith("%PDF"));
        get(t, "/api/v1/operations?type=ENTREGA&employeeId=" + emp).andExpect(jsonPath("$.total").value(1));
        get(t, "/api/v1/custodies?overdue=true&employeeId=" + emp).andExpect(jsonPath("$.items[0].overdue").value(true));
    }

    @Test void permissionsStorekeeperOperatesAuditorOnlyReads() throws Exception {
        String admin = adminToken(), alm = tokenFor("ALMACENERO"), aud = tokenFor("AUDITOR");
        long cat = newCategory(admin); long loc = newLocation(admin, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(admin, cat, loc, "Taladro"), emp = newEmployee(admin, "Perm");
        deliver(aud, emp, "[" + a1 + "]", "").andExpect(status().isForbidden());
        long doc = id(deliver(alm, emp, "[" + a1 + "]", "").andExpect(status().isOk()));
        send(alm, "/api/v1/operations/%d/reverse".formatted(doc), uid(), "{\"reason\":\"x\"}").andExpect(status().isForbidden());
        get(aud, "/api/v1/operations/" + doc).andExpect(status().isOk());
        get(aud, "/api/v1/custodies").andExpect(status().isOk());
    }
}
