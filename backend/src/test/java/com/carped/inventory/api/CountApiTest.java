package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CountApiTest extends ApiTest {

    private long open(String t, long loc) throws Exception {
        return ((Number) read(post(t, "/api/v1/counts", "{\"locationId\":" + loc + "}").andExpect(status().isCreated()), "$.count.id")).longValue();
    }
    private String code(long asset) { return jdbc.queryForObject("SELECT code FROM asset WHERE id=?", String.class, asset); }
    private String publicId(long asset) { return jdbc.queryForObject("SELECT public_id::text FROM asset WHERE id=?", String.class, asset); }
    private String scan(String t, long count, String code) throws Exception {
        return read(post(t, "/api/v1/counts/" + count + "/scan", "{\"code\":\"" + code + "\"}").andExpect(status().isOk()), "$.result");
    }
    private List<Integer> ids(String t, long count, String group) throws Exception {
        return read(get(t, "/api/v1/counts/" + count).andExpect(status().isOk()), "$." + group + "[*].assetId");
    }

    @Test void groupsFoundMissingAndUnexpectedOverTheWholeSubtree() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        long estante = newLocation(t, alm, "ESTANTE", "Estante A");
        long otro = newLocation(t, null, "ALMACEN", "Otro-" + uid());
        long a = newAsset(t, cat, alm, "Taladro"), b = newAsset(t, cat, estante, "Sierra"), c = newAsset(t, cat, estante, "Esmeril");
        long retired = newAsset(t, cat, estante, "Vieja");
        post(t, "/api/v1/assets/" + retired + "/status", "{\"status\":\"BAJA\"}").andExpect(status().isOk());
        long fuera = newAsset(t, cat, otro, "Amoladora");

        long count = open(t, alm);
        assertEquals("ENCONTRADA", scan(t, count, code(a)));                                       // por código
        assertEquals("ENCONTRADA", scan(t, count, "https://x.pe/a/" + publicId(b)));             // por URL del QR (subárbol)
        assertEquals("INESPERADA", scan(t, count, publicId(fuera)));                              // por UUID
        assertEquals(List.of((int) a, (int) b), ids(t, count, "found"));
        assertEquals(List.of((int) c), ids(t, count, "missing"));                                 // la de baja no se espera
        assertEquals(List.of((int) fuera), ids(t, count, "unexpected"));
        get(t, "/api/v1/counts/" + count).andExpect(jsonPath("$.count.found").value(2)).andExpect(jsonPath("$.count.missing").value(1))
                .andExpect(jsonPath("$.count.unexpected").value(1));
        get(t, "/api/v1/counts?locationId=" + alm).andExpect(jsonPath("$[0].id").value(count)).andExpect(jsonPath("$[0].found").value(2));

        delete(t, "/api/v1/counts/" + count + "/scan/" + a).andExpect(status().isNoContent());   // deshacer
        assertEquals(List.of((int) a, (int) c), ids(t, count, "missing"));
        post(t, "/api/v1/counts/" + count + "/scan", "{\"code\":\"NO-EXISTE\"}").andExpect(status().isNotFound());
    }

    @Test void scanIsIdempotent() throws Exception {
        String t = adminToken();
        long loc = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        long a = newAsset(t, newCategory(t), loc, "Taladro");
        long count = open(t, loc);
        post(t, "/api/v1/counts/" + count + "/scan", "{\"code\":\"" + code(a) + "\"}").andExpect(jsonPath("$.alreadyScanned").value(false));
        post(t, "/api/v1/counts/" + count + "/scan", "{\"code\":\"" + code(a).toLowerCase() + "\"}").andExpect(jsonPath("$.alreadyScanned").value(true));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM stock_count_scan WHERE count_id=?", Integer.class, count));
    }

    @Test void onlyOneOpenCountPerLocation() throws Exception {
        String t = adminToken();
        long loc = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        long count = open(t, loc);
        post(t, "/api/v1/counts", "{\"locationId\":" + loc + "}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("COUNT_ALREADY_OPEN"));
        post(t, "/api/v1/counts/" + count + "/close", "{\"markMissingAsLost\":false}").andExpect(status().isOk());
        open(t, loc);                                                                               // cerrado el anterior, se puede abrir otro
    }

    @Test void moveHereRecordsAMovement() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long loc = newLocation(t, null, "ALMACEN", "Alm-" + uid()), otro = newLocation(t, null, "ALMACEN", "Otro-" + uid());
        long fuera = newAsset(t, cat, otro, "Amoladora"), noScan = newAsset(t, cat, otro, "Otra");
        long count = open(t, loc);
        scan(t, count, code(fuera));
        post(t, "/api/v1/counts/" + count + "/move-here", "{\"assetIds\":[" + noScan + "]}").andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/counts/" + count + "/move-here", "{\"assetIds\":[" + fuera + "]}").andExpect(status().isOk())
                .andExpect(jsonPath("$.found[0].assetId").value(fuera)).andExpect(jsonPath("$.unexpected.length()").value(0));
        assertEquals(loc, jdbc.queryForObject("SELECT current_location_id FROM asset WHERE id=?", Long.class, fuera));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='MOVIMIENTO' AND to_location_id=? AND notes=?",
                Integer.class, fuera, loc, "Conteo #" + count));
    }

    @Test void closingWithMarkMissingAsLostChangesStatusAndKeepsAStableResult() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long loc = newLocation(t, null, "ALMACEN", "Alm-" + uid()), otro = newLocation(t, null, "ALMACEN", "Otro-" + uid());
        long found = newAsset(t, cat, loc, "Taladro"), missing = newAsset(t, cat, loc, "Sierra"), lost = newAsset(t, cat, loc, "Ya perdida");
        post(t, "/api/v1/assets/" + lost + "/status", "{\"status\":\"PERDIDA\"}").andExpect(status().isOk());
        long count = open(t, loc);
        scan(t, count, code(found));
        assertEquals("DISPONIBLE", jdbc.queryForObject("SELECT status FROM asset WHERE id=?", String.class, missing));   // solo al cerrar

        post(t, "/api/v1/counts/" + count + "/close", "{\"markMissingAsLost\":true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.count.status").value("CLOSED")).andExpect(jsonPath("$.missing.length()").value(2));
        assertEquals("PERDIDA", jdbc.queryForObject("SELECT status FROM asset WHERE id=?", String.class, missing));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='CAMBIO_ESTADO' AND status_after='PERDIDA' AND notes=?",
                Integer.class, missing, "No encontrada en conteo #" + count));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='CAMBIO_ESTADO'", Integer.class, lost));   // la ya perdida se omite

        // después del cierre las herramientas se mueven: el resultado guardado no cambia
        post(t, "/api/v1/assets/move", "{\"assetIds\":[" + found + "],\"toLocationId\":" + otro + "}").andExpect(status().isOk());
        assertEquals(List.of((int) found), ids(t, count, "found"));
        get(t, "/api/v1/counts/" + count).andExpect(jsonPath("$.found[0].locationId").value(loc)).andExpect(jsonPath("$.count.found").value(1));

        post(t, "/api/v1/counts/" + count + "/scan", "{\"code\":\"" + code(found) + "\"}").andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("COUNT_CLOSED"));
        post(t, "/api/v1/counts/" + count + "/close", "{\"markMissingAsLost\":false}").andExpect(status().isUnprocessableEntity());
    }

    @Test void auditorCanReadButNotOpen() throws Exception {
        String auditor = tokenFor("AUDITOR");
        long loc = newLocation(adminToken(), null, "ALMACEN", "Alm-" + uid());
        post(auditor, "/api/v1/counts", "{\"locationId\":" + loc + "}").andExpect(status().isForbidden());
        get(auditor, "/api/v1/counts").andExpect(status().isOk());
    }
}
