package com.carped.inventory.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AssetApiTest extends ApiTest {

    @Test void registeringAnAssetCreatesCodeQrIdLocationLedgerEventAndAudit() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Almacén " + uid());
        long altillo = newLocation(t, alm, "ALTILLO", "Altillo");
        var r = post(t, "/api/v1/assets", "{\"name\":\"Taladro percutor\",\"categoryId\":%d,\"locationId\":%d,\"brand\":\"Bosch\",\"acquisitionCost\":350.50}".formatted(cat, altillo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.matchesPattern("HER-\\d{6}")))
                .andExpect(jsonPath("$.publicId").exists())
                .andExpect(jsonPath("$.status").value("DISPONIBLE"))
                .andExpect(jsonPath("$.locationPath").value(org.hamcrest.Matchers.endsWith("Altillo")))
                .andExpect(jsonPath("$.locationName").value("Altillo"));
        long id = id(r);

        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='REGISTRO' AND to_location_id=?", Integer.class, id, altillo));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE entity_type='asset' AND entity_id=? AND action='CREATE'", Integer.class, id));

        get(t, "/api/v1/assets/" + id + "/timeline").andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.source=='MOVEMENT' && @.type=='REGISTRO')]").exists())
                .andExpect(jsonPath("$[?(@.source=='AUDIT' && @.type=='CREATE')]").exists());
    }

    @Test void editingChangesOnlyDataFieldsAndAuditsTheDiffButCannotMoveTheAsset() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long loc1 = newLocation(t, null, "ALMACEN", "L1-" + uid()), loc2 = newLocation(t, null, "ALMACEN", "L2-" + uid());
        long id = newAsset(t, cat, loc1, "Sierra");

        put(t, "/api/v1/assets/" + id, "{\"name\":\"Sierra circular\",\"categoryId\":%d,\"locationId\":%d,\"brand\":\"Makita\"}".formatted(cat, loc2)).andExpect(status().isOk());

        assertEquals(loc1, jdbc.queryForObject("SELECT current_location_id FROM asset WHERE id=?", Long.class, id));   // regla 12
        String diff = jdbc.queryForObject("SELECT diff::text FROM audit_log WHERE entity_type='asset' AND entity_id=? AND action='UPDATE'", String.class, id);
        assertTrue(diff.contains("Sierra circular") && diff.contains("Makita"), diff);
        assertFalse(diff.contains("serialNumber"), "solo deben figurar los campos que cambiaron: " + diff);
    }

    @Test void searchByTextCategoryLocationSubtreeAndStatusHidesRetiredByDefault() throws Exception {
        String t = adminToken(), s = "Zx" + uid();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        long est = newLocation(t, alm, "ESTANTE", "E1");
        long ok = newAsset(t, cat, est, s + " buena");
        long broken = newAsset(t, cat, est, s + " rota");
        long old = newAsset(t, cat, est, s + " vieja");
        post(t, "/api/v1/assets/" + broken + "/status", "{\"status\":\"EN_REPARACION\"}").andExpect(status().isOk());
        post(t, "/api/v1/assets/" + old + "/status", "{\"status\":\"BAJA\"}").andExpect(status().isOk());

        get(t, "/api/v1/assets?q=" + s).andExpect(jsonPath("$.total").value(2));                    // la de baja no aparece por defecto
        get(t, "/api/v1/assets?q=" + s + "&status=BAJA").andExpect(jsonPath("$.items[0].id").value(old));
        get(t, "/api/v1/assets?q=" + s + "&status=DISPONIBLE").andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].id").value(ok));
        get(t, "/api/v1/assets?q=" + s + "&locationId=" + alm).andExpect(jsonPath("$.total").value(2));     // subárbol
        get(t, "/api/v1/assets?q=" + s + "&categoryId=" + cat).andExpect(jsonPath("$.total").value(2));
        get(t, "/api/v1/assets?q=" + s + "&categoryId=" + (cat + 9999)).andExpect(jsonPath("$.total").value(0));
    }

    @Test void movingSeveralToolsRecordsOneMovementEachAndSkipsTheOnesAlreadyThere() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long alm = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        long e1 = newLocation(t, alm, "ESTANTE", "E1"), e2 = newLocation(t, alm, "ESTANTE", "E2");
        long a = newAsset(t, cat, e1, "Taladro"), b = newAsset(t, cat, null, "Amoladora"), c = newAsset(t, cat, e2, "Sierra");

        post(t, "/api/v1/assets/move", "{\"assetIds\":[%d,%d,%d],\"toLocationId\":%d,\"notes\":\"reorden\"}".formatted(a, b, c, e2))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].locationId").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is((int) e2))));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='MOVIMIENTO' AND from_location_id=? AND to_location_id=? AND notes='reorden'", Integer.class, a, e1, e2));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='MOVIMIENTO' AND from_location_id IS NULL", Integer.class, b));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='MOVIMIENTO'", Integer.class, c));   // ya estaba en E2
        get(t, "/api/v1/assets/" + a + "/timeline").andExpect(jsonPath("$[?(@.type=='MOVIMIENTO' && @.fromLocation=='E1' && @.toLocation=='E2')]").exists());
    }

    @Test void moveIsAllOrNothingAndRejectsRetiredToolsAndInactiveLocations() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long from = newLocation(t, null, "ALMACEN", "A-" + uid()), to = newLocation(t, null, "ALMACEN", "B-" + uid());
        long a = newAsset(t, cat, from, "Buena"), retired = newAsset(t, cat, from, "Retirada");
        post(t, "/api/v1/assets/" + retired + "/status", "{\"status\":\"BAJA\"}").andExpect(status().isOk());

        post(t, "/api/v1/assets/move", "{\"assetIds\":[%d,%d],\"toLocationId\":%d}".formatted(a, retired, to))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.failures[0].code").value("ASSET_RETIRED"));
        assertEquals(from, jdbc.queryForObject("SELECT current_location_id FROM asset WHERE id=?", Long.class, a));   // no se movió ninguna
        post(t, "/api/v1/assets/move", "{\"assetIds\":[%d],\"toLocationId\":%d}".formatted(a, 999999999)).andExpect(status().isUnprocessableEntity());
        post(t, "/api/v1/assets/move", "{\"assetIds\":[999999999],\"toLocationId\":%d}".formatted(to)).andExpect(status().isNotFound());
        post(tokenFor("AUDITOR"), "/api/v1/assets/move", "{\"assetIds\":[%d],\"toLocationId\":%d}".formatted(a, to)).andExpect(status().isForbidden());
    }

    @Test void statusChangesAreRecordedWithNoteAndRetiredCanBeReactivated() throws Exception {
        String t = adminToken();
        long id = newAsset(t, newCategory(t), null, "Nivel láser " + uid());
        post(t, "/api/v1/assets/" + id + "/status", "{\"status\":\"PERDIDA\",\"notes\":\"no aparece en el conteo\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PERDIDA"));
        post(t, "/api/v1/assets/" + id + "/status", "{\"status\":\"PERDIDA\"}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SAME_STATUS"));
        post(t, "/api/v1/assets/" + id + "/status", "{\"status\":\"INVENTADO\"}").andExpect(status().isBadRequest());
        post(t, "/api/v1/assets/" + id + "/status", "{\"status\":\"BAJA\"}").andExpect(status().isOk());
        post(t, "/api/v1/assets/" + id + "/status", "{\"status\":\"DISPONIBLE\",\"notes\":\"apareció\"}").andExpect(status().isOk());
        get(t, "/api/v1/assets/" + id + "/timeline")
                .andExpect(jsonPath("$[?(@.type=='CAMBIO_ESTADO' && @.statusBefore=='DISPONIBLE' && @.statusAfter=='PERDIDA' && @.notes=='no aparece en el conteo')]").exists())
;
        assertEquals(3, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='CAMBIO_ESTADO'", Integer.class, id));
    }

    @Test void publicIdResolvesTheAssetAndQrIsAPngPointingToIt() throws Exception {
        String t = adminToken();
        long id = newAsset(t, newCategory(t), null, "Escalera");
        String publicId = read(get(t, "/api/v1/assets/" + id), "$.publicId");

        get(t, "/api/v1/assets/by-public-id/" + publicId).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        get(t, "/api/v1/assets/by-public-id/" + java.util.UUID.randomUUID()).andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/assets/by-public-id/" + publicId)).andExpect(status().isUnauthorized());

        byte[] png = get(t, "/api/v1/assets/" + id + "/qr.png").andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG)).andReturn().getResponse().getContentAsByteArray();
        assertEquals((byte) 0x89, png[0]); assertEquals((byte) 'P', png[1]);
    }

    @Test void qrDecodesBackToTheAssetUrl() throws Exception {
        String t = adminToken();
        long id = newAsset(t, newCategory(t), null, "Soldadora");
        String publicId = read(get(t, "/api/v1/assets/" + id), "$.publicId");
        byte[] png = get(t, "/api/v1/assets/" + id + "/qr.png?size=400").andReturn().getResponse().getContentAsByteArray();

        java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(png));
        // se reconstruye la matriz de bits desde la imagen y se decodifica con ZXing: confirma que lo impreso es lo esperado
        int w = img.getWidth(), h = img.getHeight();
        int[] pixels = img.getRGB(0, 0, w, h, null, 0, w);
        var source = new com.google.zxing.RGBLuminanceSource(w, h, pixels);
        var text = new com.google.zxing.qrcode.QRCodeReader().decode(new com.google.zxing.BinaryBitmap(new com.google.zxing.common.HybridBinarizer(source))).getText();
        assertEquals("http://localhost:5173/a/" + publicId, text);
    }

    @Test void labelsPdfIsGeneratedForSeveralAssetsAndTemplatesAndValidatesInput() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long a = newAsset(t, cat, null, "Taladro con nombre bastante largo para forzar el ajuste de líneas en la etiqueta"), b = newAsset(t, cat, null, "Amoladora");
        for (long tpl : jdbc.queryForList("SELECT id FROM label_template WHERE active", Long.class)) {
            for (String mark : new String[]{"QR", "CODE128", "DATAMATRIX"}) {
                byte[] pdf = post(t, "/api/v1/labels/pdf", "{\"assetIds\":[%d,%d],\"templateId\":%d,\"copies\":2,\"mark\":\"%s\"}".formatted(a, b, tpl, mark))
                        .andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF)).andReturn().getResponse().getContentAsByteArray();
                assertEquals("%PDF", new String(pdf, 0, 4), "plantilla " + tpl + " " + mark);
            }
        }
        post(t, "/api/v1/labels/pdf", "{\"assetIds\":[%d],\"templateId\":1,\"mark\":\"XYZ\"}".formatted(a)).andExpect(status().isBadRequest());
        post(t, "/api/v1/labels/pdf", "{\"assetIds\":[],\"templateId\":1}").andExpect(status().isBadRequest());
        post(t, "/api/v1/labels/pdf", "{\"assetIds\":[999999999],\"templateId\":1}").andExpect(status().isNotFound());
    }

    @Test void categoriesRejectCyclesAndDeactivationWithAssets() throws Exception {
        String t = adminToken();
        long root = newCategory(t);
        long child = id(post(t, "/api/v1/asset-categories", "{\"name\":\"Hija-" + uid() + "\",\"parentId\":" + root + "}").andExpect(status().isCreated()));
        put(t, "/api/v1/asset-categories/" + root, "{\"name\":\"Raíz\",\"parentId\":" + child + "}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CATEGORY_CYCLE"));
        post(t, "/api/v1/asset-categories/" + root + "/deactivate", "{}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CATEGORY_HAS_CHILDREN"));
        newAsset(t, child, null, "Algo");
        post(t, "/api/v1/asset-categories/" + child + "/deactivate", "{}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CATEGORY_HAS_ASSETS"));
    }

    @Test void retiredAssetCannotBeEditedAndInactiveCategoryCannotBeUsed() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        long id = newAsset(t, cat, null, "Vieja");
        post(t, "/api/v1/assets/" + id + "/status", "{\"status\":\"BAJA\"}").andExpect(status().isOk());
        put(t, "/api/v1/assets/" + id, "{\"name\":\"Nueva\",\"categoryId\":" + cat + "}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("ASSET_RETIRED"));

        long unused = newCategory(t);
        post(t, "/api/v1/asset-categories/" + unused + "/deactivate", "{}").andExpect(status().isNoContent());
        post(t, "/api/v1/assets", "{\"name\":\"X\",\"categoryId\":" + unused + "}").andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("CATEGORY_INVALID"));
    }

    // ---------------- adjuntos ----------------
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Test void imageUploadIsStoredListedAndServedBackAsThePhoto() throws Exception {
        String t = adminToken();
        long id = newAsset(t, newCategory(t), null, "Con foto");
        var file = new MockMultipartFile("file", "taladro.png", "application/octet-stream", PNG);
        long att = id(mvc.perform(multipart("/api/v1/assets/" + id + "/attachments").file(file).header("Authorization", "Bearer " + t))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.mimeType").value("image/png")));

        get(t, "/api/v1/assets/" + id + "/attachments").andExpect(jsonPath("$.length()").value(1));
        get(t, "/api/v1/assets/" + id).andExpect(jsonPath("$.photoAttachmentId").value(att));
        get(t, "/api/v1/assets?size=100&q=Con foto").andExpect(jsonPath("$.items[?(@.id==" + id + ")].photoAttachmentId").value(org.hamcrest.Matchers.hasItem((int) att)));   // el listado también trae la foto
        byte[] back = get(t, "/api/v1/attachments/" + att + "/content").andExpect(status().isOk()).andExpect(content().contentType("image/png")).andReturn().getResponse().getContentAsByteArray();
        assertArrayEquals(PNG, back);
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE entity_type='asset' AND entity_id=? AND diff::text LIKE '%attachmentAdded%'", Integer.class, id));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/attachments/" + att).header("Authorization", "Bearer " + t)).andExpect(status().isNoContent());
        get(t, "/api/v1/assets/" + id + "/attachments").andExpect(jsonPath("$.length()").value(0));
        get(t, "/api/v1/assets/" + id).andExpect(jsonPath("$.photoAttachmentId").doesNotExist());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM audit_log WHERE entity_type='asset' AND entity_id=? AND diff::text LIKE '%attachmentRemoved%'", Integer.class, id));
    }

    @Test void uploadTrustsTheBytesNotTheDeclaredTypeAndRejectsExecutablesAndText() throws Exception {
        String t = adminToken();
        long id = newAsset(t, newCategory(t), null, "Sin adjuntos raros");
        for (byte[] bad : new byte[][]{"MZ\u0090\u0000 programa".getBytes(), "<script>alert(1)</script>".getBytes(), "hola".getBytes()}) {
            var file = new MockMultipartFile("file", "foto.png", "image/png", bad);        // miente: dice ser PNG
            mvc.perform(multipart("/api/v1/assets/" + id + "/attachments").file(file).header("Authorization", "Bearer " + t))
                    .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        }
        var empty = new MockMultipartFile("file", "vacio.png", "image/png", new byte[0]);
        mvc.perform(multipart("/api/v1/assets/" + id + "/attachments").file(empty).header("Authorization", "Bearer " + t)).andExpect(status().isUnprocessableEntity());
    }

    @Test void auditorCanReadButNotUploadAndFileNameIsSanitized() throws Exception {
        String admin = adminToken(), auditor = tokenFor("AUDITOR");
        long id = newAsset(admin, newCategory(admin), null, "Perm");
        var file = new MockMultipartFile("file", "../../etc/passwd.png", "image/png", PNG);
        mvc.perform(multipart("/api/v1/assets/" + id + "/attachments").file(file).header("Authorization", "Bearer " + auditor)).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/assets/" + id + "/attachments").file(file).header("Authorization", "Bearer " + admin)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("/"))));
    }

    @Test void filteringByACategoryIncludesAllItsDescendants() throws Exception {
        String t = adminToken();
        long abuelo = newCategory(t);
        long padre = id(post(t, "/api/v1/asset-categories", "{\"name\":\"Hijo-" + uid() + "\",\"parentId\":" + abuelo + "}"));
        long nieto = id(post(t, "/api/v1/asset-categories", "{\"name\":\"Nieto-" + uid() + "\",\"parentId\":" + padre + "}"));
        long asset = newAsset(t, nieto, null, "Herramienta nieta");
        get(t, "/api/v1/assets?size=100&categoryId=" + abuelo).andExpect(jsonPath("$.items[?(@.id==" + asset + ")]").isNotEmpty());   // dos niveles abajo
        get(t, "/api/v1/assets?size=100&categoryId=" + padre).andExpect(jsonPath("$.items[?(@.id==" + asset + ")]").isNotEmpty());
        get(t, "/api/v1/assets?size=100&categoryId=" + newCategory(t)).andExpect(jsonPath("$.items[?(@.id==" + asset + ")]").isEmpty());
    }

    @Test void batchCreatesNIdenticalToolsEachWithItsOwnCodeAndRegistro() throws Exception {
        String t = adminToken();
        long cat = newCategory(t), loc = newLocation(t, null, "ALMACEN", "Alm-" + uid());
        var r = post(t, "/api/v1/assets/batch", "{\"asset\":{\"name\":\"Martillo\",\"categoryId\":%d,\"locationId\":%d},\"quantity\":3}".formatted(cat, loc))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[*].locationId").value(org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is((int) loc))));
        java.util.List<String> codes = read(r, "$[*].code");
        assertEquals(3, new java.util.HashSet<>(codes).size(), codes.toString());
        java.util.List<Integer> ids = read(r, "$[*].id");
        for (Integer id : ids)
            assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM asset_movement WHERE asset_id=? AND type='REGISTRO' AND to_location_id=?", Integer.class, id.longValue(), loc));
    }

    @Test void batchValidatesQuantitySerialAndPermission() throws Exception {
        String t = adminToken();
        long cat = newCategory(t);
        String body = "{\"asset\":{\"name\":\"Llave\",\"categoryId\":%d%s},\"quantity\":%d}";
        post(t, "/api/v1/assets/batch", body.formatted(cat, "", 0)).andExpect(status().isBadRequest());
        post(t, "/api/v1/assets/batch", body.formatted(cat, "", 101)).andExpect(status().isBadRequest());
        String serial = "S-" + uid();
        post(t, "/api/v1/assets/batch", body.formatted(cat, ",\"serialNumber\":\"" + serial + "\"", 2))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.code").value("SERIAL_WITH_QUANTITY"));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM asset WHERE serial_number=?", Integer.class, serial));
        post(t, "/api/v1/assets/batch", body.formatted(cat, ",\"serialNumber\":\"" + serial + "\"", 1)).andExpect(status().isCreated());
        post(tokenFor("AUDITOR"), "/api/v1/assets/batch", body.formatted(cat, "", 2)).andExpect(status().isForbidden());
    }
}
