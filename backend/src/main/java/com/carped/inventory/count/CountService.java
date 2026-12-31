package com.carped.inventory.count;

import com.carped.inventory.asset.dto.MoveRequest;
import com.carped.inventory.asset.dto.StatusRequest;
import com.carped.inventory.asset.model.AssetStatus;
import com.carped.inventory.asset.service.AssetService;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.DataClassRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conteo físico de una ubicación (y todo lo que cuelga de ella).
 * Mientras está abierto, los grupos se calculan en vivo; al cerrarlo se guarda una foto en stock_count_result.
 */
@Service @RequiredArgsConstructor @Transactional
public class CountService {
    public record CountRow(Long id, Long locationId, String locationCode, String locationPath, String status,
                           OffsetDateTime startedAt, String startedBy, OffsetDateTime closedAt, String closedBy, String notes,
                           long found, long missing, long unexpected) {}
    public record Item(Long assetId, String code, String name, String status, String result,
                       Long locationId, String locationPath, OffsetDateTime scannedAt) {}
    public record Detail(CountRow count, List<Item> found, List<Item> missing, List<Item> unexpected) {}
    public record ScanResult(Long assetId, String code, String name, String result, boolean alreadyScanned, String locationPath) {}

    private static final Pattern UUID_RE = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");
    private static final String USER = "coalesce(nullif(trim(concat_ws(' ', %1$s.first_name, %1$s.paternal_surname)), ''), %1$s.username)";
    private static final String PATH = "(select string_agg(x.name, ' › ' order by x.depth) from location x where %1$s.path like concat(x.path, '%%'))";
    /** Herramientas del conteo c (ubicación cl): la foto si está cerrado, o el cálculo en vivo si está abierto. */
    private static final String ITEMS = """
        select r.asset_id, r.result, r.location_id, r.status, s.scanned_at
          from stock_count_result r left join stock_count_scan s on s.count_id = r.count_id and s.asset_id = r.asset_id
         where r.count_id = c.id
        union all
        select a.id,
               case when s.asset_id is null then 'NO_ESCANEADA' when al.path like cl.path || '%' then 'ENCONTRADA' else 'INESPERADA' end,
               a.current_location_id, a.status, s.scanned_at
          from asset a left join location al on al.id = a.current_location_id
          left join stock_count_scan s on s.count_id = c.id and s.asset_id = a.id
         where c.status = 'OPEN' and (s.asset_id is not null or (a.status <> 'BAJA' and al.path like cl.path || '%'))""";
    // ponytail: el cálculo en vivo recorre asset por cada conteo abierto; si crece mucho, filtrar por subárbol con índice
    private static final String LIST = """
        select c.id, c.location_id, cl.code as location_code, %s as location_path, c.status,
               c.started_at, %s as started_by, c.closed_at, %s as closed_by, c.notes,
               t.found, t.missing, t.unexpected
          from stock_count c join location cl on cl.id = c.location_id
          join app_user us on us.id = c.started_by left join app_user uc on uc.id = c.closed_by
          cross join lateral (select count(*) filter (where i.result = 'ENCONTRADA') as found,
                                     count(*) filter (where i.result = 'NO_ESCANEADA') as missing,
                                     count(*) filter (where i.result = 'INESPERADA') as unexpected
                                from (%s) i(asset_id, result, location_id, status, scanned_at)) t
        """.formatted(PATH.formatted("cl"), USER.formatted("us"), USER.formatted("uc"), ITEMS);
    private static final String DETAIL_ITEMS = """
        select a.id as asset_id, a.code, a.name, i.status, i.result, i.location_id, %s as location_path, i.scanned_at
          from stock_count c join location cl on cl.id = c.location_id
          cross join lateral (%s) i(asset_id, result, location_id, status, scanned_at)
          join asset a on a.id = i.asset_id left join location l on l.id = i.location_id
         where c.id = ?""".formatted(PATH.formatted("l"), ITEMS);

    private final JdbcTemplate jdbc;
    private final AssetService assets;
    private final AuditService audit;
    private final CurrentUser current;
    private final EntityManager em;   // AssetService escribe con JPA: se vacía antes de leer con SQL

    @Transactional(readOnly = true)
    public List<CountRow> list(Long locationId, String status) {
        return jdbc.query(LIST + " where (cast(? as bigint) is null or c.location_id = ?) and (cast(? as varchar) is null or c.status = ?) order by c.id desc limit 200",
                new DataClassRowMapper<>(CountRow.class), locationId, locationId, status, status);
    }

    @Transactional(readOnly = true)
    public Detail detail(Long id) {
        CountRow row = jdbc.query(LIST + " where c.id = ?", new DataClassRowMapper<>(CountRow.class), id).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Conteo no encontrado: " + id));
        List<Item> items = jdbc.query(DETAIL_ITEMS + " order by a.code", new DataClassRowMapper<>(Item.class), id);
        return new Detail(row, group(items, "ENCONTRADA"), group(items, "NO_ESCANEADA"), group(items, "INESPERADA"));
    }

    public Detail open(Long locationId, String notes) {
        Integer active = jdbc.queryForObject("select count(*) from location where id = ? and active", Integer.class, locationId);
        if (active == 0) throw new BusinessException("LOCATION_INVALID", "La ubicación no existe o está desactivada");
        List<Long> open = jdbc.queryForList("select id from stock_count where location_id = ? and status = 'OPEN'", Long.class, locationId);
        if (!open.isEmpty()) throw new BusinessException("COUNT_ALREADY_OPEN", "Ya hay un conteo abierto en esta ubicación (#" + open.get(0) + ")");
        Long id = jdbc.queryForObject("insert into stock_count(location_id, started_by, notes) values (?, ?, ?) returning id", Long.class,
                locationId, current.id(), notes == null || notes.isBlank() ? null : notes.trim());   // carrera: el índice único responde 409
        audit.created("stock_count", id, Map.of("locationId", locationId));
        return detail(id);
    }

    /** Acepta el UUID del QR, la URL /a/&lt;uuid&gt; o el código HER-000123. Escanear dos veces no duplica. */
    public ScanResult scan(Long id, String code) {
        lockOpen(id);
        Long assetId = resolve(code);
        boolean already = jdbc.update("insert into stock_count_scan(count_id, asset_id, scanned_by) values (?, ?, ?) on conflict do nothing",
                id, assetId, current.id()) == 0;
        Item it = jdbc.query(DETAIL_ITEMS + " and i.asset_id = ?", new DataClassRowMapper<>(Item.class), id, assetId).get(0);
        return new ScanResult(it.assetId(), it.code(), it.name(), it.result(), already, it.locationPath());
    }

    public void unscan(Long id, Long assetId) {
        lockOpen(id);
        jdbc.update("delete from stock_count_scan where count_id = ? and asset_id = ?", id, assetId);
    }

    /** Trae a la ubicación del conteo las herramientas escaneadas que estaban registradas en otro sitio. */
    public Detail moveHere(Long id, List<Long> assetIds) {
        Long locationId = lockOpen(id);
        Set<Long> ids = new LinkedHashSet<>(assetIds);
        Integer scanned = jdbc.queryForObject("select count(*) from stock_count_scan where count_id = ? and asset_id = any(?)", Integer.class,
                id, ids.toArray(Long[]::new));
        if (scanned != ids.size()) throw new BusinessException("NOT_SCANNED", "Solo se pueden mover herramientas escaneadas en este conteo");
        assets.move(new MoveRequest(List.copyOf(ids), locationId, "Conteo #" + id));
        em.flush();
        return detail(id);
    }

    /** Cierra y guarda la foto. Con markMissingAsLost, cada no escaneada pasa a PERDIDA (las que ya lo están se omiten). */
    public Detail close(Long id, boolean markMissingAsLost) {
        lockOpen(id);
        int lost = 0;
        if (markMissingAsLost) {
            for (Item it : detail(id).missing()) {
                if (it.status().equals(AssetStatus.PERDIDA.name())) continue;
                assets.changeStatus(it.assetId(), new StatusRequest(AssetStatus.PERDIDA, "No encontrada en conteo #" + id));
                lost++;
            }
            em.flush();
        }
        jdbc.update("""
            insert into stock_count_result(count_id, asset_id, result, location_id, status)
            select c.id, i.asset_id, i.result, i.location_id, i.status
              from stock_count c join location cl on cl.id = c.location_id
              cross join lateral (%s) i(asset_id, result, location_id, status, scanned_at)
             where c.id = ?""".formatted(ITEMS), id);
        jdbc.update("update stock_count set status = 'CLOSED', closed_at = now(), closed_by = ?, version = version + 1 where id = ?", current.id(), id);
        audit.other("stock_count", id, "OTHER", Map.of("closed", true, "markedLost", lost));
        return detail(id);
    }

    // ---------------- helpers ----------------
    /** Bloquea el conteo (escaneos y cierre simultáneos se esperan) y devuelve su ubicación. */
    private Long lockOpen(Long id) {
        Map<String, Object> c = jdbc.queryForList("select location_id, status from stock_count where id = ? for update", id).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Conteo no encontrado: " + id));
        if (!"OPEN".equals(c.get("status"))) throw new BusinessException("COUNT_CLOSED", "El conteo ya está cerrado");
        return ((Number) c.get("location_id")).longValue();
    }

    private Long resolve(String code) {
        String s = code == null ? "" : code.trim();
        if (s.contains("/l/")) throw new BusinessException("NOT_AN_ASSET", "Eso es la etiqueta de una ubicación, no de una herramienta");
        Matcher m = UUID_RE.matcher(s);
        List<Long> ids = m.find()
                ? jdbc.queryForList("select id from asset where public_id = ?::uuid", Long.class, m.group())
                : jdbc.queryForList("select id from asset where upper(code) = upper(?)", Long.class, s);
        if (ids.isEmpty()) throw new NotFoundException("No se encontró la herramienta: " + s);
        return ids.get(0);
    }

    private static List<Item> group(List<Item> items, String result) {
        return items.stream().filter(i -> i.result().equals(result)).toList();
    }
}
