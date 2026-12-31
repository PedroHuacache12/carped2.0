package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReportApiTest extends ApiTest {

    @Test void dashboardReflectsRealStateAndAddsUp() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        newAsset(t, cat, loc, "Uno"); long a2 = newAsset(t, cat, null, "Dos");
        var before = get(t, "/api/v1/dashboard");
        int repairBefore = ((Number) read(before, "$.byStatus.EN_REPARACION")).intValue();
        int noLocBefore = ((Number) read(before, "$.withoutLocation")).intValue();
        post(t, "/api/v1/assets/" + a2 + "/status", "{\"status\":\"EN_REPARACION\"}").andExpect(status().isOk());
        var r = get(t, "/api/v1/dashboard").andExpect(status().isOk());
        assertEquals(repairBefore + 1, ((Number) read(r, "$.byStatus.EN_REPARACION")).intValue());
        assertEquals(noLocBefore, ((Number) read(r, "$.withoutLocation")).intValue());
        long sum = 0;
        for (String s : new String[]{"DISPONIBLE", "EN_REPARACION", "DANADA", "PERDIDA"}) sum += ((Number) read(r, "$.byStatus." + s)).longValue();
        assertEquals(((Number) read(r, "$.totalAssets")).longValue(), sum);            // el total no cuenta las de baja
        r.andExpect(jsonPath("$.recent[0].assetId").value(a2)).andExpect(jsonPath("$.recent[0].type").value("CAMBIO_ESTADO"));
    }

    @Test void everyReportRunsOnRealSql() throws Exception {
        String t = adminToken();
        var cat = get(t, "/api/v1/reports").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        java.util.List<String> names = com.jayway.jsonpath.JsonPath.read(cat, "$[*].name");
        assertEquals(java.util.List.of("inventory", "movements", "no-location", "not-available"), names);
        for (String n : names) get(t, "/api/v1/reports/" + n + "?from=2020-01-01&to=2099-01-01&days=0").andExpect(status().isOk()).andExpect(jsonPath("$.columns").isArray()).andExpect(jsonPath("$.rows").isArray());
        get(t, "/api/v1/reports/nope").andExpect(status().isNotFound());
    }

    @Test void reportsReflectDataAndCsvIsExcelSafe() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = id(post(t, "/api/v1/assets", "{\"name\":\"=cmd|' /C calc'!A0, con \\\"comillas\\\"\",\"categoryId\":%d,\"locationId\":%d}".formatted(cat, loc)).andExpect(status().isCreated()));
        get(t, "/api/v1/reports/inventory").andExpect(jsonPath("$.rows[?(@[3]=~/.*calc.*/)]").exists());
        var csv = get(t, "/api/v1/reports/inventory?format=csv").andExpect(status().isOk()).andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("inventory.csv"))).andReturn().getResponse();
        String body = new String(csv.getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(body.startsWith("﻿"));
        assertTrue(body.contains("\"'=cmd|"), "la celda que empieza con '=' debe neutralizarse");
        assertTrue(body.contains("\"\"comillas\"\""));
        assertNotNull(a);
    }

    @Test void inventoryShowsTheFullPathAndNoLocationListsOrphans() throws Exception {
        String t = adminToken(); long cat = newCategory(t);
        String alm = "Alm-" + uid();
        long a = newLocation(t, null, "ALMACEN", alm), alt = newLocation(t, a, "ALTILLO", "Altillo 1");
        String name = "Ruta-" + uid(), orphan = "Huérfana-" + uid();
        newAsset(t, cat, alt, name); newAsset(t, cat, null, orphan);
        get(t, "/api/v1/reports/inventory").andExpect(jsonPath("$.rows[?(@[3]=='%s')][0]".formatted(name)).value(alm + " › Altillo 1"));
        get(t, "/api/v1/reports/no-location").andExpect(jsonPath("$.rows[?(@[1]=='%s')]".formatted(orphan)).exists())
                .andExpect(jsonPath("$.rows[?(@[1]=='%s')]".formatted(name)).doesNotExist());
    }

    @Test void permissions() throws Exception {
        String aud = tokenFor("AUDITOR");
        get(aud, "/api/v1/dashboard").andExpect(status().isOk());
        get(aud, "/api/v1/reports/inventory").andExpect(status().isOk());
        get(aud, "/api/v1/reports/inventory?format=csv").andExpect(status().isOk());   // el auditor sí exporta
    }
}
