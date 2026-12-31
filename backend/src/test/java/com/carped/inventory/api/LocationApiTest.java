package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class LocationApiTest extends ApiTest {

    private String path(long id) { return jdbc.queryForObject("SELECT path FROM location WHERE id=?", String.class, id); }
    private int depth(long id) { return jdbc.queryForObject("SELECT depth FROM location WHERE id=?", Integer.class, id); }

    @Test void buildsAnArbitraryDepthHierarchyWithoutFixedLevels() throws Exception {
        String t = adminToken(), s = uid();
        long sede = newLocation(t, null, "ZONA", "Sede " + s);
        long alm = newLocation(t, sede, "ALMACEN", "Almacén central");
        long altillo = newLocation(t, alm, "ALTILLO", "Altillo");
        long estante = newLocation(t, altillo, "ESTANTE", "Estante A");
        long nivel = newLocation(t, estante, "NIVEL", "Nivel 2");
        long patio = newLocation(t, alm, "PATIO", "Patio");                 // otra rama con menos niveles

        assertEquals("/" + sede + "/" + alm + "/" + altillo + "/" + estante + "/" + nivel + "/", path(nivel));
        assertEquals(4, depth(nivel));
        assertEquals(2, depth(patio));
    }

    @Test void treeEndpointReturnsNestedNodesWithSubtreeAssetCounts() throws Exception {
        String t = adminToken(), s = uid();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Almacén " + s);
        long altillo = newLocation(t, alm, "ALTILLO", "Altillo");
        newAsset(t, cat, altillo, "Taladro"); newAsset(t, cat, altillo, "Sierra"); newAsset(t, cat, alm, "Escalera");

        String json = get(t, "/api/v1/locations/tree").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int total = ((java.util.List<Integer>) com.jayway.jsonpath.JsonPath.read(json, "$[?(@.id==" + alm + ")].assetCount")).get(0);
        int inner = ((java.util.List<Integer>) com.jayway.jsonpath.JsonPath.read(json, "$[?(@.id==" + alm + ")].children[0].assetCount")).get(0);
        assertEquals(3, total);          // incluye los del subárbol
        assertEquals(2, inner);
    }

    @Test void movingANodeRewritesPathAndDepthOfItsWholeSubtreeAndKeepsAssetsInPlace() throws Exception {
        String t = adminToken(), s = uid();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Almacén " + s);
        long altillo = newLocation(t, alm, "ALTILLO", "Altillo");
        long cuarto2 = newLocation(t, alm, "ZONA", "Cuarto 2");
        long estante = newLocation(t, altillo, "ESTANTE", "Estante A");
        long nivel = newLocation(t, estante, "NIVEL", "Nivel 1");
        long asset = newAsset(t, cat, nivel, "Taladro");

        post(t, "/api/v1/locations/" + estante + "/move", "{\"newParentId\":" + cuarto2 + "}").andExpect(status().isOk());

        assertEquals("/" + alm + "/" + cuarto2 + "/" + estante + "/", path(estante));
        assertEquals("/" + alm + "/" + cuarto2 + "/" + estante + "/" + nivel + "/", path(nivel));
        assertEquals(3, depth(nivel));
        assertEquals(nivel, jdbc.queryForObject("SELECT current_location_id FROM asset WHERE id=?", Long.class, asset));   // el activo no se movió
        get(t, "/api/v1/assets?locationId=" + cuarto2).andExpect(jsonPath("$.total").value(1));
        get(t, "/api/v1/assets?locationId=" + altillo).andExpect(jsonPath("$.total").value(0));
    }

    @Test void cannotMoveANodeInsideItsOwnDescendants() throws Exception {
        String t = adminToken();
        long a = newLocation(t, null, "ALMACEN", "A-" + uid());
        long b = newLocation(t, a, "ZONA", "B");
        long c = newLocation(t, b, "ESTANTE", "C");
        post(t, "/api/v1/locations/" + a + "/move", "{\"newParentId\":" + c + "}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("LOCATION_CYCLE"));
        post(t, "/api/v1/locations/" + a + "/move", "{\"newParentId\":" + a + "}").andExpect(status().isUnprocessableEntity());
    }

    @Test void siblingsCannotShareNameButDifferentParentsCan() throws Exception {
        String t = adminToken(), s = uid();
        long a = newLocation(t, null, "ALMACEN", "Alm-A-" + s), b = newLocation(t, null, "ALMACEN", "Alm-B-" + s);
        newLocation(t, a, "ESTANTE", "Estante 1");
        post(t, "/api/v1/locations", "{\"parentId\":%d,\"typeId\":%d,\"name\":\"ESTANTE 1\"}".formatted(a, typeId("ESTANTE"))).andExpect(status().isConflict());
        newLocation(t, b, "ESTANTE", "Estante 1");     // otro padre: permitido
    }

    @Test void cannotDeactivateALocationWithAssetsOrActiveChildren() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        long est = newLocation(t, alm, "ESTANTE", "E1");
        newAsset(t, cat, est, "Martillo");

        post(t, "/api/v1/locations/" + alm + "/deactivate", "{}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("LOCATION_HAS_CHILDREN"));
        post(t, "/api/v1/locations/" + est + "/deactivate", "{}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("LOCATION_HAS_ASSETS"));

        long vacio = newLocation(t, alm, "ESTANTE", "Vacío");
        post(t, "/api/v1/locations/" + vacio + "/deactivate", "{}").andExpect(status().isNoContent());
        assertFalse(jdbc.queryForObject("SELECT active FROM location WHERE id=?", Boolean.class, vacio));
    }

    @Test void locationTypesAreManagedByName() throws Exception {
        String n = "Estante metalico " + uid();
        post(tokenFor("ALMACENERO"), "/api/v1/location-types", "{\"name\":\"" + n + "\"}").andExpect(status().isForbidden());
        post(adminToken(), "/api/v1/location-types", "{\"name\":\"" + n + "\"}").andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.startsWith("ESTANTE_METALICO_")))
                .andExpect(jsonPath("$.active").value(true));
        post(adminToken(), "/api/v1/location-types", "{\"name\":\"" + n.toUpperCase() + "\"}").andExpect(status().isUnprocessableEntity());
        post(adminToken(), "/api/v1/location-types", "{\"name\":\"\"}").andExpect(status().isBadRequest());
    }

    @Test void renameKeepsCodeAndInUseTypeCannotBeDeactivated() throws Exception {
        String n = "Galpon " + uid();
        post(adminToken(), "/api/v1/location-types", "{\"name\":\"" + n + "\"}").andExpect(status().isCreated());
        long id = jdbc.queryForObject("SELECT id FROM location_type WHERE name=?", Long.class, n);
        String code = jdbc.queryForObject("SELECT code FROM location_type WHERE id=?", String.class, id);

        put(adminToken(), "/api/v1/location-types/" + id, "{\"name\":\"" + n + " B\"}").andExpect(status().isOk());
        assertEquals(code, jdbc.queryForObject("SELECT code FROM location_type WHERE id=?", String.class, id));

        post(adminToken(), "/api/v1/locations", "{\"name\":\"Loc " + uid() + "\",\"typeId\":" + id + "}").andExpect(status().isCreated());
        post(adminToken(), "/api/v1/location-types/" + id + "/deactivate", "{}").andExpect(status().isUnprocessableEntity());

        jdbc.update("UPDATE location SET active=false WHERE type_id=?", id);
        post(adminToken(), "/api/v1/location-types/" + id + "/deactivate", "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        get(adminToken(), "/api/v1/location-types").andExpect(jsonPath("$[?(@.id==" + id + ")]").isEmpty());
        get(adminToken(), "/api/v1/location-types/all").andExpect(jsonPath("$[?(@.id==" + id + ")]").isNotEmpty());
        post(adminToken(), "/api/v1/locations", "{\"name\":\"Otra " + uid() + "\",\"typeId\":" + id + "}").andExpect(status().isUnprocessableEntity());
        post(adminToken(), "/api/v1/location-types/" + id + "/activate", "{}").andExpect(status().isOk());
    }

    @Test void everyLocationHasAShortCodeAndIsFoundByItsQrOrCode() throws Exception {
        String t = adminToken(), s = uid();
        long alm = newLocation(t, null, "ALMACEN", "Almacén " + s);
        long alt = newLocation(t, alm, "ALTILLO", "Altillo 1");
        long est = id(post(t, "/api/v1/locations", "{\"parentId\":%d,\"typeId\":%d,\"name\":\"Estante 3\",\"code\":\" e3 %s \"}".formatted(alt, typeId("ESTANTE"), s)));
        newAsset(t, newCategory(t), est, "Taladro");

        assertEquals("UBI-%04d".formatted(alm), jdbc.queryForObject("SELECT code FROM location WHERE id=?", String.class, alm));   // código automático
        String code = "E3-" + s.toUpperCase();
        get(t, "/api/v1/locations/" + est).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code))                                   // mayúsculas, sin espacios
                .andExpect(jsonPath("$.path").value("Almacén " + s + " › Altillo 1 › Estante 3"))
                .andExpect(jsonPath("$.assetCount").value(1));
        String uuid = jdbc.queryForObject("SELECT public_id::text FROM location WHERE id=?", String.class, est);
        get(t, "/api/v1/locations/lookup?code=" + uuid).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(est));
        get(t, "/api/v1/locations/lookup?code=" + code.toLowerCase()).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(est));
        get(t, "/api/v1/locations/lookup?code=NO-EXISTE-" + s).andExpect(status().isNotFound());

        // el código es único sin importar mayúsculas; al editar sin código vuelve al automático
        post(t, "/api/v1/locations", "{\"parentId\":%d,\"typeId\":%d,\"name\":\"Otro\",\"code\":\"%s\"}".formatted(alt, typeId("ESTANTE"), code.toLowerCase()))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("LOCATION_CODE_TAKEN"));
        put(t, "/api/v1/locations/" + est, "{\"typeId\":%d,\"name\":\"Estante 3\",\"code\":\"\"}".formatted(typeId("ESTANTE"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("UBI-%04d".formatted(est)));

        // etiquetas de ubicación en todas las plantillas y marcas
        for (long tpl : jdbc.queryForList("SELECT id FROM label_template WHERE active", Long.class))
            for (String mark : new String[]{"QR", "CODE128", "DATAMATRIX"}) {
                byte[] pdf = post(t, "/api/v1/labels/locations/pdf", "{\"locationIds\":[%d,%d,%d],\"templateId\":%d,\"mark\":\"%s\"}".formatted(alm, alt, est, tpl, mark))
                        .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
                assertEquals("%PDF", new String(pdf, 0, 4));
            }
        post(t, "/api/v1/labels/locations/pdf", "{\"locationIds\":[999999999],\"templateId\":1}").andExpect(status().isNotFound());
        post(tokenFor("AUDITOR"), "/api/v1/labels/locations/pdf", "{\"locationIds\":[%d],\"templateId\":1}".formatted(est)).andExpect(status().isOk());
    }

    @Test void rackPositionInThe3dPlanIsSavedAndReturnedInTheTree() throws Exception {
        String t = adminToken();
        long alm = newLocation(t, null, "ALMACEN", "Nave " + uid());
        long rack = newLocation(t, alm, "ESTANTE", "Rack A");
        String json = get(t, "/api/v1/locations/tree").andReturn().getResponse().getContentAsString();
        assertEquals(java.util.List.of(), com.jayway.jsonpath.JsonPath.read(json, "$..[?(@.id==" + rack + " && @.x)]"));   // sin ubicar: el visor la acomoda

        put(t, "/api/v1/locations/" + rack + "/layout", "{\"x\":4.256,\"z\":-2,\"rotY\":90}").andExpect(status().isOk())
                .andExpect(jsonPath("$.x").value(4.26)).andExpect(jsonPath("$.z").value(-2.0)).andExpect(jsonPath("$.rotY").value(90.0));
        json = get(t, "/api/v1/locations/tree").andReturn().getResponse().getContentAsString();
        assertEquals(4.26, ((java.util.List<Double>) com.jayway.jsonpath.JsonPath.read(json, "$..[?(@.id==" + rack + ")].x")).get(0));

        put(t, "/api/v1/locations/" + rack + "/layout", "{\"x\":1,\"z\":1}").andExpect(status().isBadRequest());
        put(t, "/api/v1/locations/" + rack + "/layout", "{\"x\":9999,\"z\":1,\"rotY\":0}").andExpect(status().isBadRequest());
        put(tokenFor("AUDITOR"), "/api/v1/locations/" + rack + "/layout", "{\"x\":1,\"z\":1,\"rotY\":0}").andExpect(status().isForbidden());
    }

    @Test void levelsAreAddedInBulkAndNumberedAfterTheExistingOnes() throws Exception {
        String t = adminToken();
        long est = newLocation(t, null, "ESTANTE", "Estante " + uid());
        post(t, "/api/v1/locations/" + est + "/levels", "{\"count\":3}").andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].name").value("Nivel 1")).andExpect(jsonPath("$[2].name").value("Nivel 3"))
                .andExpect(jsonPath("$[0].typeCode").value("NIVEL")).andExpect(jsonPath("$[0].parentId").value(est));
        post(t, "/api/v1/locations/" + est + "/levels", "{\"count\":2}").andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].name").value("Nivel 4")).andExpect(jsonPath("$[1].name").value("Nivel 5"));
        assertEquals(5, jdbc.queryForObject("SELECT count(*) FROM location WHERE parent_id=?", Integer.class, est));
        post(t, "/api/v1/locations/" + est + "/levels", "{\"count\":0}").andExpect(status().isBadRequest());
        post(t, "/api/v1/locations/" + est + "/levels", "{\"count\":31}").andExpect(status().isBadRequest());
        post(tokenFor("AUDITOR"), "/api/v1/locations/" + est + "/levels", "{\"count\":1}").andExpect(status().isForbidden());
    }
}
