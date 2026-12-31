package com.carped.inventory.importer;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.asset.model.AssetStatus;
import com.carped.inventory.asset.service.AssetService;
import com.carped.inventory.asset.service.CategoryService;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.location.dto.LocationRequest;
import com.carped.inventory.location.service.LocationService;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Importa herramientas desde un Excel. Primero arma un plan (sin escribir nada) y, si no hay errores, lo aplica
 * usando los servicios normales: así cada alta, movimiento y cambio de estado queda en el historial.
 */
@Service @RequiredArgsConstructor
public class ImportService {
    static final int MAX_ROWS = 5000;
    static final long MAX_BYTES = 5 * 1024 * 1024;
    static final String[] HEADERS = {"Código", "Nombre*", "Categoría*", "Marca", "Modelo", "Serie", "Ubicación", "Estado",
            "Fecha de compra", "Proveedor", "Costo", "Notas"};
    private static final String NOTE = "Importado desde Excel";
    private static final Map<String, AssetStatus> STATUS = Map.ofEntries(
            Map.entry("disponible", AssetStatus.DISPONIBLE), Map.entry("en reparacion", AssetStatus.EN_REPARACION),
            Map.entry("en_reparacion", AssetStatus.EN_REPARACION), Map.entry("reparacion", AssetStatus.EN_REPARACION),
            Map.entry("danada", AssetStatus.DANADA), Map.entry("danado", AssetStatus.DANADA),
            Map.entry("perdida", AssetStatus.PERDIDA), Map.entry("perdido", AssetStatus.PERDIDA),
            Map.entry("baja", AssetStatus.BAJA), Map.entry("de baja", AssetStatus.BAJA));
    private static final Map<AssetStatus, String> STATUS_LABEL = Map.of(AssetStatus.DISPONIBLE, "Disponible",
            AssetStatus.EN_REPARACION, "En reparación", AssetStatus.DANADA, "Dañada", AssetStatus.PERDIDA, "Perdida", AssetStatus.BAJA, "Baja");
    private static final List<DateTimeFormatter> DATES = java.util.stream.Stream.of("d/M/uuuu", "d-M-uuuu", "uuuu-M-d", "uuuu/M/d")
            .map(f -> DateTimeFormatter.ofPattern(f).withResolverStyle(java.time.format.ResolverStyle.STRICT)).toList();

    private final AssetService assets;
    private final CategoryService categories;
    private final LocationService locations;
    private final AuditService audit;
    private final NamedParameterJdbcTemplate jdbc;

    // ------------------------------------------------------------------ plantilla
    public byte[] template() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sh = wb.createSheet("Herramientas");
            Font bold = wb.createFont(); bold.setBold(true);
            CellStyle head = wb.createCellStyle(); head.setFont(bold);
            head.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex()); head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            CellStyle date = wb.createCellStyle(); date.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy"));
            Row h = sh.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) { Cell c = h.createCell(i); c.setCellValue(HEADERS[i]); c.setCellStyle(head); }
            Row ex = sh.createRow(1);
            String[] sample = {"", "Taladro percutor", "Herramientas eléctricas", "Bosch", "GSB 13 RE", "SN-12345",
                    "Almacén Central > Altillo 1 > Estante 3", "Disponible"};
            for (int i = 0; i < sample.length; i++) ex.createCell(i).setCellValue(sample[i]);
            Cell d = ex.createCell(8); d.setCellValue(LocalDate.of(2024, 3, 15)); d.setCellStyle(date);
            ex.createCell(9).setCellValue("Sodimac");
            ex.createCell(10).setCellValue(350.00);
            ex.createCell(11).setCellValue("Con maletín");
            int[] widths = {12, 28, 26, 14, 14, 14, 40, 15, 16, 18, 10, 30};
            for (int i = 0; i < widths.length; i++) sh.setColumnWidth(i, widths[i] * 256);
            sh.createFreezePane(0, 1);
            DataValidationHelper dv = sh.getDataValidationHelper();
            DataValidation states = dv.createValidation(dv.createExplicitListConstraint(STATUS_LABEL.values().stream().sorted().toArray(String[]::new)),
                    new CellRangeAddressList(1, MAX_ROWS, 7, 7));
            states.setShowErrorBox(true);
            sh.addValidationData(states);

            Sheet ins = wb.createSheet("Instrucciones");
            String[] lines = {
                    "Cómo llenar la plantilla",
                    "",
                    "• Una fila por herramienta. Borre la fila de ejemplo antes de importar.",
                    "• Código: déjelo vacío para registrar una herramienta nueva (el sistema le asigna HER-000123).",
                    "  Si escribe un código existente, se actualiza esa herramienta con las celdas que no estén vacías.",
                    "• Nombre y Categoría son obligatorios para las nuevas. Si la categoría no existe, se crea.",
                    "• Ubicación: escriba la ruta completa separada por \">\" (Almacén Central > Altillo 1 > Estante 3)",
                    "  o el código de la etiqueta del estante (ALT1-E03). Las partes de la ruta que no existan se crean.",
                    "• Estado: Disponible, En reparación, Dañada, Perdida o Baja. Si lo deja vacío: Disponible.",
                    "• Fecha de compra: DD/MM/AAAA. Costo: número sin símbolo de moneda (350.50).",
                    "• Una misma serie no puede repetirse en el archivo.",
                    "• Máximo " + MAX_ROWS + " filas por archivo.",
                    "",
                    "Al subir el archivo verá una vista previa: no se guarda nada hasta que pulse Importar.",
                    "Si alguna fila tiene errores, no se importa nada: corrija el Excel y vuelva a subirlo."};
            for (int i = 0; i < lines.length; i++) ins.createRow(i).createCell(0).setCellValue(lines[i]);
            ins.getRow(0).getCell(0).setCellStyle(head);
            ins.setColumnWidth(0, 110 * 256);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    // ------------------------------------------------------------------ revisar / aplicar
    @Transactional(readOnly = true)
    public ImportResult preview(MultipartFile file) { return plan(read(file)).result(); }

    @Transactional
    public ImportResult apply(MultipartFile file) {
        Plan p = plan(read(file));
        if (p.errorCount() > 0) return p.result();
        for (Cat c : p.newCats) c.id = categories.create(new CategoryRequest(null, c.name)).id();
        for (Node n : p.newNodes) n.id = locations.create(new LocationRequest(n.parent == null ? null : n.parent.id, n.typeId, null, n.name)).id();
        for (RowPlan r : p.rows) {
            switch (r.action) {
                case "CREAR" -> {
                    AssetResponse a = assets.create(request(r, null));
                    r.code = a.code();
                    if (r.status != AssetStatus.DISPONIBLE) assets.changeStatus(a.id(), new StatusRequest(r.status, NOTE));
                }
                case "ACTUALIZAR" -> {
                    Existing e = r.existing;
                    boolean retired = e.status == AssetStatus.BAJA;
                    if (retired && r.statusChange) assets.changeStatus(e.id, new StatusRequest(r.status, NOTE));   // reactivar antes de editar
                    if (r.fieldsChanged) assets.update(e.id, request(r, e));
                    if (r.moveNeeded) assets.move(new MoveRequest(List.of(e.id), r.location.id, NOTE));
                    if (!retired && r.statusChange) assets.changeStatus(e.id, new StatusRequest(r.status, NOTE));
                }
                default -> { }
            }
        }
        ImportResult res = p.result();
        audit.other("asset_import", 0L, "OTHER", Map.of("file", Objects.toString(file.getOriginalFilename(), ""),
                "created", res.created(), "updated", res.updated(), "newCategories", p.newCats.size(), "newLocations", p.newNodes.size()));
        return res;
    }

    private AssetRequest request(RowPlan r, Existing e) {
        Raw x = r.raw;
        if (e == null) return new AssetRequest(x.name, null, r.category.id, x.brand, x.model, x.serial, x.acquiredOn, x.supplier, x.cost, x.notes,
                r.location == null ? null : r.location.id);
        return new AssetRequest(or(x.name, e.name), e.description, r.category == null ? e.categoryId : r.category.id, or(x.brand, e.brand),
                or(x.model, e.model), or(x.serial, e.serial), x.acquiredOn != null ? x.acquiredOn : e.acquiredOn, or(x.supplier, e.supplier),
                x.cost != null ? x.cost : e.cost, or(x.notes, e.notes), null);
    }
    private static String or(String a, String b) { return a != null ? a : b; }

    // ------------------------------------------------------------------ lectura del Excel
    /** Una fila del Excel ya convertida. Celdas vacías = null. */
    static class Raw {
        int n; String code, name, category, brand, model, serial, location, status, supplier, notes;
        LocalDate acquiredOn; BigDecimal cost; final List<String> errors = new ArrayList<>();
    }

    private List<Raw> read(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new BusinessException("IMPORT_EMPTY", "Seleccione un archivo Excel (.xlsx)");
        if (file.getSize() > MAX_BYTES) throw new BusinessException("IMPORT_TOO_BIG", "El archivo supera los 5 MB: divídalo en partes");
        try (InputStream in = file.getInputStream(); Workbook wb = new XSSFWorkbook(in)) {
            return read(wb.getSheetAt(0), wb.getCreationHelper().createFormulaEvaluator());
        } catch (BusinessException e) { throw e;
        } catch (Exception e) {
            throw new BusinessException("IMPORT_BAD_FILE", "No se pudo leer el archivo: debe ser un Excel .xlsx (use la plantilla)");
        }
    }

    private List<Raw> read(Sheet sh, FormulaEvaluator ev) {
        DataFormatter fmt = new DataFormatter();
        Row head = sh.getRow(sh.getFirstRowNum());
        Map<String, Integer> col = new HashMap<>();
        if (head != null) for (Cell c : head) {
            String k = norm(fmt.formatCellValue(c).replaceAll("\\(.*?\\)", "").replace("*", ""));
            String key = switch (k) {
                case "codigo" -> "code"; case "nombre" -> "name"; case "categoria" -> "category"; case "marca" -> "brand";
                case "modelo" -> "model"; case "serie", "numero de serie", "n de serie", "nro de serie" -> "serial"; case "ubicacion" -> "location";
                case "estado" -> "status"; case "fecha de compra", "fecha" -> "date"; case "proveedor" -> "supplier"; case "costo" -> "cost";
                case "notas", "nota", "observaciones" -> "notes"; default -> null;
            };
            if (key != null) col.putIfAbsent(key, c.getColumnIndex());
        }
        if (!col.containsKey("name") || !col.containsKey("category"))
            throw new BusinessException("IMPORT_BAD_HEADER", "La primera hoja no tiene las columnas Nombre y Categoría en la primera fila: use la plantilla");

        List<Raw> out = new ArrayList<>();
        for (int i = sh.getFirstRowNum() + 1; i <= sh.getLastRowNum(); i++) {
            Row row = sh.getRow(i);
            if (row == null) continue;
            Raw r = new Raw();
            r.n = i + 1;
            java.util.function.Function<String, String> text = k -> {
                Integer j = col.get(k);
                if (j == null || row.getCell(j) == null) return null;
                String v = fmt.formatCellValue(row.getCell(j), ev).trim().replaceAll("\\s+", " ");
                return v.isEmpty() ? null : v;
            };
            r.code = text.apply("code"); r.name = text.apply("name"); r.category = text.apply("category"); r.brand = text.apply("brand");
            r.model = text.apply("model"); r.serial = text.apply("serial"); r.location = text.apply("location"); r.status = text.apply("status");
            r.supplier = text.apply("supplier"); r.notes = text.apply("notes");
            String date = text.apply("date"), cost = text.apply("cost");
            if (Arrays.asList(r.code, r.name, r.category, r.brand, r.model, r.serial, r.location, r.status, r.supplier, r.notes, date, cost)
                    .stream().allMatch(Objects::isNull)) continue;   // fila vacía
            if (out.size() == MAX_ROWS) throw new BusinessException("IMPORT_TOO_MANY_ROWS", "El archivo tiene más de " + MAX_ROWS + " filas: divídalo en partes");
            if (date != null) {
                Cell c = row.getCell(col.get("date"));
                if (numeric(c, ev)) r.acquiredOn = DateUtil.getLocalDateTime(c.getNumericCellValue()).toLocalDate();
                else r.acquiredOn = parseDate(date);
                if (r.acquiredOn == null) r.errors.add("Fecha de compra no válida: «" + date + "» (use DD/MM/AAAA)");
                else if (r.acquiredOn.isAfter(LocalDate.now().plusDays(1)) || r.acquiredOn.getYear() < 1950) {
                    r.errors.add("Fecha de compra fuera de rango: " + r.acquiredOn.format(DateTimeFormatter.ofPattern("dd/MM/uuuu")));
                    r.acquiredOn = null;
                }
            }
            if (cost != null) {
                Cell c = row.getCell(col.get("cost"));
                r.cost = numeric(c, ev) ? BigDecimal.valueOf(c.getNumericCellValue()) : parseCost(cost);
                if (r.cost == null) r.errors.add("Costo no válido: «" + cost + "» (escriba solo el número, ej. 350.50)");
                else if (r.cost.signum() < 0) { r.errors.add("El costo no puede ser negativo"); r.cost = null; }
                else if (r.cost.compareTo(new BigDecimal("9999999999.99")) > 0) { r.errors.add("Costo demasiado alto"); r.cost = null; }
                else r.cost = r.cost.setScale(2, RoundingMode.HALF_UP);
            }
            out.add(r);
        }
        return out;
    }

    private static boolean numeric(Cell c, FormulaEvaluator ev) {
        CellType t = c.getCellType() == CellType.FORMULA ? ev.evaluateFormulaCell(c) : c.getCellType();
        return t == CellType.NUMERIC;
    }
    private static LocalDate parseDate(String s) {
        for (DateTimeFormatter f : DATES) try { return LocalDate.parse(s, f); } catch (DateTimeParseException ignored) { }
        return null;
    }
    private static BigDecimal parseCost(String s) {
        String v = s.replaceAll("(?i)s/\\.?|\\s", "");
        v = v.contains(".") ? v.replace(",", "") : v.replace(",", ".");
        try { return new BigDecimal(v); } catch (NumberFormatException e) { return null; }
    }

    /** Compara sin mayúsculas, tildes ni espacios de más. */
    static String norm(String s) {
        return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    }

    // ------------------------------------------------------------------ plan
    static class Cat { Long id; final String name; Cat(Long id, String name) { this.id = id; this.name = name; } }
    static class Node {
        Long id; final String name, code; final Node parent; final Long typeId; final boolean active;
        Node(Long id, String name, String code, Node parent, Long typeId, boolean active) {
            this.id = id; this.name = name; this.code = code; this.parent = parent; this.typeId = typeId; this.active = active;
        }
        String display() { return parent == null ? name : parent.display() + " › " + name; }
    }
    record Existing(Long id, String code, String name, String description, Long categoryId, String brand, String model, String serial,
                    LocalDate acquiredOn, String supplier, BigDecimal cost, AssetStatus status, Long locationId, String notes) {}
    static class RowPlan {
        Raw raw; String action, code; Existing existing; Cat category; Node location; AssetStatus status;
        boolean fieldsChanged, moveNeeded, statusChange;
    }

    class Plan {
        final List<RowPlan> rows = new ArrayList<>();
        final List<Cat> newCats = new ArrayList<>();
        final List<Node> newNodes = new ArrayList<>();
        final Map<String, Cat> cats = new HashMap<>();
        final Map<Long, String> catNames = new HashMap<>();
        final Set<String> inactiveCats = new HashSet<>();
        final Map<Long, Node> nodes = new HashMap<>();
        final Map<String, Node> byCode = new HashMap<>();
        final Map<Node, Map<String, Node>> children = new HashMap<>();
        final Map<String, List<Node>> byName = new HashMap<>();
        final Node root = new Node(null, "", null, null, null, true);
        final Map<String, Long> typeIds = new HashMap<>();

        long errorCount() { return rows.stream().filter(r -> r.action.equals("ERROR")).count(); }

        ImportResult result() {
            int c = 0, u = 0, same = 0, e = 0;
            List<ImportResult.Row> out = new ArrayList<>();
            for (RowPlan r : rows) {
                switch (r.action) { case "CREAR" -> c++; case "ACTUALIZAR" -> u++; case "SIN_CAMBIOS" -> same++; default -> e++; }
                Existing x = r.existing;
                String category = r.category != null ? r.category.name : x == null ? r.raw.category : catNames.get(x.categoryId);
                String location = r.location != null ? r.location.display() : x != null && x.locationId != null && nodes.containsKey(x.locationId)
                        ? nodes.get(x.locationId).display() : r.raw.location;
                AssetStatus st = r.status != null ? r.status : x == null ? null : x.status;
                out.add(new ImportResult.Row(r.raw.n, r.action, r.code, r.raw.name != null ? r.raw.name : x == null ? null : x.name,
                        category, location, st == null ? r.raw.status : STATUS_LABEL.get(st), r.raw.errors));
            }
            return new ImportResult(rows.size(), c, u, same, e, newCats.stream().map(x -> x.name).toList(),
                    newNodes.stream().map(Node::display).toList(), out);
        }
    }

    private Plan plan(List<Raw> raws) {
        if (raws.isEmpty()) throw new BusinessException("IMPORT_NO_ROWS", "El archivo no tiene filas con herramientas");
        Plan p = new Plan();
        var none = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource();
        jdbc.query("SELECT id, name, active FROM asset_category ORDER BY active DESC, id", none, rs -> {
            String k = norm(rs.getString("name"));
            p.catNames.put(rs.getLong("id"), rs.getString("name"));
            if (rs.getBoolean("active")) p.cats.putIfAbsent(k, new Cat(rs.getLong("id"), rs.getString("name")));
            else p.inactiveCats.add(k);
        });
        jdbc.query("SELECT id, code FROM location_type WHERE active", none, rs -> { p.typeIds.put(norm(rs.getString("code")), rs.getLong("id")); });
        jdbc.query("SELECT id, name FROM location_type WHERE active", none, rs -> { p.typeIds.putIfAbsent(norm(rs.getString("name")), rs.getLong("id")); });
        jdbc.query("SELECT id, parent_id, code, name, type_id, active FROM location ORDER BY depth, id", none, rs -> {
            Node parent = rs.getObject("parent_id") == null ? null : p.nodes.get(rs.getLong("parent_id"));
            Node n = new Node(rs.getLong("id"), rs.getString("name"), rs.getString("code"), parent, rs.getLong("type_id"), rs.getBoolean("active"));
            p.nodes.put(n.id, n);
            if (n.code != null) p.byCode.put(n.code.toUpperCase(Locale.ROOT), n);
            p.children.computeIfAbsent(parent == null ? p.root : parent, k -> new HashMap<>()).putIfAbsent(norm(n.name), n);
            p.byName.computeIfAbsent(norm(n.name), k -> new ArrayList<>()).add(n);
        });
        Set<String> codes = raws.stream().map(r -> r.code).filter(Objects::nonNull).map(c -> c.toUpperCase(Locale.ROOT)).collect(Collectors.toSet());
        Map<String, Existing> existing = new HashMap<>();
        if (!codes.isEmpty()) jdbc.query("""
                SELECT id, code, name, description, category_id, brand, model, serial_number, acquired_on, supplier, acquisition_cost,
                       status, current_location_id, notes FROM asset WHERE upper(code) IN (:codes)""", Map.of("codes", codes), rs -> {
            Date d = rs.getDate("acquired_on");
            existing.put(rs.getString("code").toUpperCase(Locale.ROOT), new Existing(rs.getLong("id"), rs.getString("code"), rs.getString("name"),
                    rs.getString("description"), rs.getLong("category_id"), rs.getString("brand"), rs.getString("model"), rs.getString("serial_number"),
                    d == null ? null : d.toLocalDate(), rs.getString("supplier"), rs.getBigDecimal("acquisition_cost"),
                    AssetStatus.valueOf(rs.getString("status")), (Long) rs.getObject("current_location_id", Long.class), rs.getString("notes")));
        });

        Map<String, Integer> seenCodes = new HashMap<>(), seenSerials = new HashMap<>();
        for (Raw r : raws) {
            RowPlan rp = new RowPlan();
            rp.raw = r;
            List<String> err = r.errors;
            length(err, "Nombre", r.name, 150); length(err, "Categoría", r.category, 100); length(err, "Marca", r.brand, 100);
            length(err, "Modelo", r.model, 100); length(err, "Serie", r.serial, 100); length(err, "Proveedor", r.supplier, 150);
            length(err, "Notas", r.notes, 500);
            if (r.code != null) {
                String k = r.code.toUpperCase(Locale.ROOT);
                Integer prev = seenCodes.putIfAbsent(k, r.n);
                if (prev != null) err.add("El código " + r.code + " ya aparece en la fila " + prev);
                rp.existing = existing.get(k);
                if (rp.existing == null) err.add("No existe ninguna herramienta con el código " + r.code + " (déjelo vacío para registrarla como nueva)");
                else rp.code = rp.existing.code;
            } else {
                if (r.name == null) err.add("Falta el nombre");
                if (r.category == null) err.add("Falta la categoría");
            }
            if (r.serial != null) {
                Integer prev = seenSerials.putIfAbsent(norm(r.serial), r.n);
                if (prev != null) err.add("La serie " + r.serial + " está repetida (también en la fila " + prev + ")");
            }
            if (r.status != null) {
                rp.status = STATUS.get(norm(r.status));
                if (rp.status == null) err.add("Estado no válido: «" + r.status + "» (use Disponible, En reparación, Dañada, Perdida o Baja)");
            } else if (rp.existing == null) rp.status = AssetStatus.DISPONIBLE;
            if (r.category != null && r.category.length() <= 100) rp.category = category(p, r.category, err);
            if (r.location != null) rp.location = location(p, r.location, err);

            Existing e = rp.existing;
            if (!err.isEmpty()) rp.action = "ERROR";
            else if (e == null) rp.action = "CREAR";
            else {
                rp.fieldsChanged = diff(r.name, e.name) || diff(r.brand, e.brand) || diff(r.model, e.model) || diff(r.serial, e.serial)
                        || diff(r.supplier, e.supplier) || diff(r.notes, e.notes)
                        || (r.acquiredOn != null && !r.acquiredOn.equals(e.acquiredOn))
                        || (r.cost != null && (e.cost == null || r.cost.compareTo(e.cost) != 0))
                        || (rp.category != null && !Objects.equals(rp.category.id, e.categoryId));
                rp.moveNeeded = rp.location != null && !Objects.equals(rp.location.id, e.locationId);
                rp.statusChange = rp.status != null && rp.status != e.status;
                AssetStatus finalStatus = rp.status != null ? rp.status : e.status;
                if (e.status == AssetStatus.BAJA && finalStatus == AssetStatus.BAJA && (rp.fieldsChanged || rp.moveNeeded)) {
                    err.add(e.code + " está de baja: para editarla o moverla cambie también su Estado");
                    rp.action = "ERROR";
                } else rp.action = rp.fieldsChanged || rp.moveNeeded || rp.statusChange ? "ACTUALIZAR" : "SIN_CAMBIOS";
            }
            p.rows.add(rp);
        }
        return p;
    }

    private static void length(List<String> err, String field, String v, int max) {
        if (v != null && v.length() > max) err.add(field + " demasiado largo (máximo " + max + " caracteres)");
    }
    private static boolean diff(String v, String current) { return v != null && !v.equals(current); }

    private Cat category(Plan p, String name, List<String> err) {
        String k = norm(name);
        Cat c = p.cats.get(k);
        if (c != null) return c;
        if (p.inactiveCats.contains(k)) { err.add("La categoría «" + name + "» está desactivada: reactívela o use otra"); return null; }
        c = new Cat(null, name);
        p.cats.put(k, c);
        p.newCats.add(c);
        return c;
    }

    /** Código de etiqueta, ruta "A > B > C" (crea lo que falte) o el nombre de una ubicación que no se repite. */
    private Node location(Plan p, String value, List<String> err) {
        if (!value.contains(">") && !value.contains("›")) {
            Node n = p.byCode.get(value.toUpperCase(Locale.ROOT));
            if (n == null) {
                List<Node> same = p.byName.getOrDefault(norm(value), List.of());
                if (same.size() == 1) n = same.get(0);
                else if (same.size() > 1) { err.add("Hay varias ubicaciones llamadas «" + value + "»: escriba la ruta completa (Almacén > Altillo > Estante) o el código"); return null; }
                else if (value.contains(" ") || !value.matches(".*\\d.*")) return path(p, List.of(value), err);   // nombre de un almacén nuevo
                else { err.add("No existe la ubicación con código «" + value + "»: escriba el código de la etiqueta o la ruta completa (Almacén > Altillo > Estante)"); return null; }
            }
            return active(n, err);
        }
        List<String> parts = Arrays.stream(value.split("[>›]")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        if (parts.isEmpty()) { err.add("Ubicación vacía"); return null; }
        return path(p, parts, err);
    }

    private Node path(Plan p, List<String> parts, List<String> err) {
        Node cur = p.root;
        for (int i = 0; i < parts.size(); i++) {
            String name = parts.get(i);
            if (name.length() > 120) { err.add("Nombre de ubicación demasiado largo: «" + name + "»"); return null; }
            Node next = p.children.getOrDefault(cur, Map.of()).get(norm(name));
            if (next == null && cur == p.root) {   // la ruta empieza en un nivel interno con nombre único (ej. "Altillo 1 > Estante 3")
                List<Node> same = p.byName.getOrDefault(norm(name), List.of());
                if (same.size() == 1) next = same.get(0);
            }
            if (next == null) {
                Node parent = cur == p.root ? null : cur;
                next = new Node(null, name, null, parent, typeFor(p, name, parent == null), true);
                p.children.computeIfAbsent(cur, k -> new HashMap<>()).put(norm(name), next);
                p.byName.computeIfAbsent(norm(name), k -> new ArrayList<>()).add(next);
                p.newNodes.add(next);
            } else if (!next.active) { err.add("La ubicación «" + next.display() + "» está desactivada"); return null; }
            cur = next;
        }
        return cur;
    }

    private static Node active(Node n, List<String> err) {
        if (n.active) return n;
        err.add("La ubicación «" + n.display() + "» está desactivada");
        return null;
    }

    /** Tipo según la primera palabra ("Altillo 1" → Altillo, "Estante 3" → Estante); si no, Almacén para la raíz y Zona para el resto. */
    private static Long typeFor(Plan p, String name, boolean root) {
        Long t = p.typeIds.get(norm(name).split(" ")[0]);
        if (t != null) return t;
        t = p.typeIds.get(root ? "almacen" : "zona");
        return t != null ? t : p.typeIds.values().iterator().next();
    }
}
