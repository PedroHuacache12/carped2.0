package com.carped.inventory.api;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ImportApiTest extends ApiTest {
    static final String[] HEAD = {"Código", "Nombre*", "Categoría*", "Marca", "Modelo", "Serie", "Ubicación", "Estado", "Fecha de compra", "Proveedor", "Costo", "Notas"};

    /** Excel con la fila de encabezados de la plantilla y las filas dadas (celdas de texto; "" = vacía). */
    static byte[] xlsx(String[]... rows) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Herramientas");
            Row h = sh.createRow(0);
            for (int i = 0; i < HEAD.length; i++) h.createCell(i).setCellValue(HEAD[i]);
            for (int r = 0; r < rows.length; r++) {
                Row row = sh.createRow(r + 1);
                for (int i = 0; i < rows[r].length; i++) if (!rows[r][i].isEmpty()) row.createCell(i).setCellValue(rows[r][i]);
            }
            wb.write(out);
            return out.toByteArray();
        }
    }
    ResultActions upload(String token, String url, byte[] file) throws Exception {
        return mvc.perform(multipart(url).file(new MockMultipartFile("file", "inv.xlsx", "application/octet-stream", file)).header("Authorization", "Bearer " + token));
    }
    int count(String sql, Object... args) { return jdbc.queryForObject(sql, Integer.class, args); }

    @Test void templateDownloadsAsValidXlsxWithHeadersExampleAndInstructions() throws Exception {
        byte[] body = get(adminToken(), "/api/v1/imports/assets/template.xlsx").andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("plantilla")))
                .andReturn().getResponse().getContentAsByteArray();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(body))) {
            assertEquals("Nombre*", wb.getSheetAt(0).getRow(0).getCell(1).getStringCellValue());
            assertEquals("Taladro percutor", wb.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
            assertNotNull(wb.getSheet("Instrucciones"));
        }
    }

    @Test void previewReportsActionsAndNewCatalogsButWritesNothing() throws Exception {
        String t = adminToken(), s = uid();
        int assetsBefore = count("SELECT count(*) FROM asset"), locsBefore = count("SELECT count(*) FROM location"), catsBefore = count("SELECT count(*) FROM asset_category");
        byte[] f = xlsx(new String[]{"", "Taladro " + s, "Cat " + s, "Bosch", "", "SN-" + s, "Alm " + s + " > Altillo 1 > Estante 3", "Disponible", "15/03/2024", "", "350.5"},
                new String[]{"", "", "Cat " + s},
                new String[]{"HER-999999"},
                new String[]{"", "Sierra " + s, "Cat " + s, "", "", "SN-" + s, "", "Rota", "31/02/2024", "", "-3"});
        upload(t, "/api/v1/imports/assets/preview", f).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.errors").value(3))
                .andExpect(jsonPath("$.newCategories[0]").value("Cat " + s))
                .andExpect(jsonPath("$.newLocations.length()").value(3))
                .andExpect(jsonPath("$.rows[0].action").value("CREAR"))
                .andExpect(jsonPath("$.rows[0].row").value(2))
                .andExpect(jsonPath("$.rows[1].errors[0]").value("Falta el nombre"))
                .andExpect(jsonPath("$.rows[2].errors[0]").value(org.hamcrest.Matchers.containsString("HER-999999")))
                .andExpect(jsonPath("$.rows[3].errors.length()").value(4));   // fecha, costo, serie repetida, estado
        assertEquals(assetsBefore, count("SELECT count(*) FROM asset"));
        assertEquals(locsBefore, count("SELECT count(*) FROM location"));
        assertEquals(catsBefore, count("SELECT count(*) FROM asset_category"));
    }

    @Test void importCreatesAssetsPathLocationsAndCategoriesOnce() throws Exception {
        String t = adminToken(), s = uid();
        long alm = newLocation(t, null, "ALMACEN", "Central " + s);
        String path = "central " + s + " > Altillo 1 > Estante 3";   // la raíz ya existe (sin distinguir mayúsculas)
        byte[] f = xlsx(new String[]{"", "Taladro " + s, "Eléctricas " + s, "Bosch", "GSB", "S1-" + s, path, "", "2024-03-15", "Sodimac", "350,50", "ok"},
                new String[]{"", "Amoladora " + s, "ELECTRICAS " + s, "", "", "", path, "En reparación"});
        upload(t, "/api/v1/imports/assets", f).andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.rows[0].code").value(org.hamcrest.Matchers.matchesPattern("HER-\\d{6}")));

        assertEquals(1, count("SELECT count(*) FROM asset_category WHERE name = ?", "Eléctricas " + s));
        Long estante = jdbc.queryForObject("SELECT e.id FROM location e JOIN location a ON a.id = e.parent_id WHERE a.parent_id = ? AND a.name = 'Altillo 1' AND e.name = 'Estante 3'", Long.class, alm);
        assertEquals("ALTILLO", jdbc.queryForObject("SELECT t.code FROM location l JOIN location_type t ON t.id = l.type_id WHERE l.name='Altillo 1' AND l.parent_id=?", String.class, alm));
        assertEquals(2, count("SELECT count(*) FROM asset WHERE current_location_id = ?", estante));
        assertEquals(0, new java.math.BigDecimal("350.50").compareTo(jdbc.queryForObject("SELECT acquisition_cost FROM asset WHERE name = ?", java.math.BigDecimal.class, "Taladro " + s)));
        Long amol = jdbc.queryForObject("SELECT id FROM asset WHERE name = ?", Long.class, "Amoladora " + s);
        assertEquals("EN_REPARACION", jdbc.queryForObject("SELECT status FROM asset WHERE id = ?", String.class, amol));
        assertEquals(1, count("SELECT count(*) FROM asset_movement WHERE asset_id = ? AND type = 'REGISTRO'", amol));
        assertEquals(1, count("SELECT count(*) FROM asset_movement WHERE asset_id = ? AND type = 'CAMBIO_ESTADO'", amol));
    }

    @Test void updatingByCodeMovesAndChangesStatusThroughTheLedger() throws Exception {
        String t = adminToken(), s = uid();
        long cat = newCategory(t);
        long a = newLocation(t, null, "ALMACEN", "A " + s);
        long b = newLocation(t, null, "ALMACEN", "B " + s);
        String bCode = jdbc.queryForObject("SELECT code FROM location WHERE id = ?", String.class, b);
        long id = newAsset(t, cat, a, "Martillo");
        String code = jdbc.queryForObject("SELECT code FROM asset WHERE id = ?", String.class, id);
        long same = newAsset(t, cat, a, "Llave");
        String sameCode = jdbc.queryForObject("SELECT code FROM asset WHERE id = ?", String.class, same);

        byte[] f = xlsx(new String[]{code.toLowerCase(), "", "", "Stanley", "", "", bCode, "Dañada"}, new String[]{sameCode});
        upload(t, "/api/v1/imports/assets/preview", f).andExpect(jsonPath("$.updated").value(1)).andExpect(jsonPath("$.unchanged").value(1));
        upload(t, "/api/v1/imports/assets", f).andExpect(status().isOk()).andExpect(jsonPath("$.updated").value(1));

        assertEquals("Martillo", jdbc.queryForObject("SELECT name FROM asset WHERE id = ?", String.class, id));   // vacío = no se toca
        assertEquals("Stanley", jdbc.queryForObject("SELECT brand FROM asset WHERE id = ?", String.class, id));
        assertEquals(b, jdbc.queryForObject("SELECT current_location_id FROM asset WHERE id = ?", Long.class, id));
        assertEquals("DANADA", jdbc.queryForObject("SELECT status FROM asset WHERE id = ?", String.class, id));
        assertEquals(1, count("SELECT count(*) FROM asset_movement WHERE asset_id = ? AND type = 'MOVIMIENTO' AND from_location_id = ? AND to_location_id = ?", id, a, b));
        assertEquals(1, count("SELECT count(*) FROM asset_movement WHERE asset_id = ? AND type = 'CAMBIO_ESTADO' AND status_after = 'DANADA'", id));
        assertEquals(1, count("SELECT count(*) FROM asset_movement WHERE asset_id = ?", same));   // sin cambios: solo su REGISTRO
    }

    @Test void fileWithErrorsIsRejectedAndNothingIsSaved() throws Exception {
        String t = adminToken(), s = uid();
        byte[] f = xlsx(new String[]{"", "Bueno " + s, "Cat " + s, "", "", "", "Nuevo " + s},
                new String[]{"", "Malo " + s, "Cat " + s, "", "", "", "", "", "", "", "abc"});
        upload(t, "/api/v1/imports/assets", f).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IMPORT_HAS_ERRORS"))
                .andExpect(jsonPath("$.rows[0].row").value(3));
        assertEquals(0, count("SELECT count(*) FROM asset WHERE name LIKE ?", "%" + s));
        assertEquals(0, count("SELECT count(*) FROM asset_category WHERE name = ?", "Cat " + s));
        assertEquals(0, count("SELECT count(*) FROM location WHERE name = ?", "Nuevo " + s));
    }

    @Test void notAnExcelFileIsAClearError() throws Exception {
        upload(adminToken(), "/api/v1/imports/assets/preview", "hola".getBytes()).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("IMPORT_BAD_FILE"));
    }

    @Test void withoutWritePermissionIsForbidden() throws Exception {
        String t = tokenFor("AUDITOR");
        get(t, "/api/v1/imports/assets/template.xlsx").andExpect(status().isForbidden());
        upload(t, "/api/v1/imports/assets/preview", xlsx(new String[]{"", "X", "Y"})).andExpect(status().isForbidden());
        upload(t, "/api/v1/imports/assets", xlsx(new String[]{"", "X", "Y"})).andExpect(status().isForbidden());
    }
}
