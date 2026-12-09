package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ReportApiTest extends ApiTest {

    @Test void dashboardReflectsRealStateAndAddsUp() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a1 = newAsset(t, cat, loc, "Uno"), a2 = newAsset(t, cat, loc, "Dos"), emp = newEmployee(t, "Dash");
        int before = ((Number) read(get(t, "/api/v1/dashboard"), "$.byStatus.ASIGNADO")).intValue();
        int openBefore = ((Number) read(get(t, "/api/v1/dashboard"), "$.openIncidents")).intValue();
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/operations/deliveries").header("Authorization", "Bearer " + t).header("Idempotency-Key", uid())
                .contentType(MediaType.APPLICATION_JSON).content("{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"assetIds\":[%d]}".formatted(emp, a1))).andExpect(status().isOk());
        post(t, "/api/v1/incidents", "{\"assetId\":%d,\"type\":\"DANO\",\"description\":\"x\"}".formatted(a2)).andExpect(status().isCreated());
        var r = get(t, "/api/v1/dashboard").andExpect(status().isOk());
        assertEquals(before + 1, ((Number) read(r, "$.byStatus.ASIGNADO")).intValue());
        assertEquals(openBefore + 1, ((Number) read(r, "$.openIncidents")).intValue());
        long sum = 0;
        for (String s : new String[]{"DISPONIBLE", "ASIGNADO", "EN_MANTENIMIENTO", "FUERA_DE_SERVICIO", "PERDIDO", "BAJA"}) sum += ((Number) read(r, "$.byStatus." + s)).longValue();
        assertEquals(((Number) read(r, "$.totalAssets")).longValue(), sum);
        r.andExpect(jsonPath("$.movementsLast7Days.length()").value(7)).andExpect(jsonPath("$.topHolders").isArray());
    }

    @Test void everyReportRunsOnRealSql() throws Exception {
        String t = adminToken();
        var cat = get(t, "/api/v1/reports").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        java.util.List<String> names = com.jayway.jsonpath.JsonPath.read(cat, "$[*].name");
        assertTrue(names.size() >= 8);
        for (String n : names) get(t, "/api/v1/reports/" + n + "?from=2020-01-01&to=2099-01-01&days=0").andExpect(status().isOk()).andExpect(jsonPath("$.columns").isArray()).andExpect(jsonPath("$.rows").isArray());
        get(t, "/api/v1/reports/nope").andExpect(status().isNotFound());
    }

    @Test void reportsReflectDataAndCsvIsExcelSafe() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = id(post(t, "/api/v1/assets", "{\"name\":\"=cmd|' /C calc'!A0, con \\\"comillas\\\"\",\"categoryId\":%d,\"locationId\":%d}".formatted(cat, loc)).andExpect(status().isCreated()));
        get(t, "/api/v1/reports/inventory").andExpect(jsonPath("$.rows[?(@[1]=~/.*calc.*/)]").exists());
        var csv = get(t, "/api/v1/reports/inventory?format=csv").andExpect(status().isOk()).andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("inventory.csv"))).andReturn().getResponse();
        String body = new String(csv.getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(body.startsWith("﻿"));
        assertTrue(body.contains("\"'=cmd|"), "la celda que empieza con '=' debe neutralizarse");
        assertTrue(body.contains("\"\"comillas\"\""));
        assertNotNull(a);
    }

    @Test void idleAndOverdueReports() throws Exception {
        String t = adminToken(); long cat = newCategory(t); long loc = newLocation(t, null, "ALMACEN", "A-" + uid());
        long a = newAsset(t, cat, loc, "Olvidada"), emp = newEmployee(t, "Tarde");
        get(t, "/api/v1/reports/idle?days=0").andExpect(jsonPath("$.rows[?(@[1]=='Olvidada')]").exists());
        get(t, "/api/v1/reports/idle?days=30").andExpect(jsonPath("$.rows[?(@[1]=='Olvidada')]").doesNotExist());
        mvc.perform(MockMvcRequestBuilders.post("/api/v1/operations/deliveries").header("Authorization", "Bearer " + t).header("Idempotency-Key", uid())
                .contentType(MediaType.APPLICATION_JSON).content("{\"employeeId\":%d,\"kind\":\"PERMANENTE\",\"expectedReturnAt\":\"2020-01-01T00:00:00Z\",\"assetIds\":[%d]}".formatted(emp, a))).andExpect(status().isOk());
        get(t, "/api/v1/reports/overdue").andExpect(jsonPath("$.rows[?(@[0]=='Tarde')]").exists());
    }

    @Test void permissions() throws Exception {
        String aud = tokenFor("AUDITOR");
        get(aud, "/api/v1/dashboard").andExpect(status().isOk());
        get(aud, "/api/v1/reports/inventory").andExpect(status().isOk());
        get(aud, "/api/v1/reports/inventory?format=csv").andExpect(status().isOk());   // el auditor sí exporta
    }
}
