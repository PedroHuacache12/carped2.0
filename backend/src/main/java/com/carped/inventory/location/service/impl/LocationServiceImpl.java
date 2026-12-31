package com.carped.inventory.location.service.impl;

import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.location.dto.*;
import com.carped.inventory.location.model.Location;
import com.carped.inventory.location.model.LocationType;
import com.carped.inventory.location.repository.LocationRepository;
import com.carped.inventory.location.repository.LocationTypeRepository;
import com.carped.inventory.location.service.LocationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service @RequiredArgsConstructor @Transactional
public class LocationServiceImpl implements LocationService {
    private final LocationRepository repo;
    private final LocationTypeRepository types;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public List<LocationNode> tree() {
        List<Location> all = repo.findByActiveTrueOrderByPath();
        Map<Long, LocationType> typeById = new HashMap<>();
        types.findAll().forEach(t -> typeById.put(t.getId(), t));
        Map<Long, Long> own = new HashMap<>();
        repo.countAssetsPerLocation().forEach(c -> own.put(c.getLocationId(), c.getTotal()));

        Map<Long, LocationNode> nodes = new LinkedHashMap<>();
        List<LocationNode> roots = new ArrayList<>();
        for (Location l : all) {                               // ordenados por path: el padre siempre antecede al hijo
            long subtree = all.stream().filter(x -> x.getPath().startsWith(l.getPath())).mapToLong(x -> own.getOrDefault(x.getId(), 0L)).sum();
            LocationType t = typeById.get(l.getTypeId());
            LocationNode n = LocationNode.of(l, t.getCode(), t.getName(), subtree);
            nodes.put(l.getId(), n);
            LocationNode parent = l.getParentId() == null ? null : nodes.get(l.getParentId());
            (parent == null ? roots : parent.children()).add(n);
        }
        return roots;
    }

    public LocationNode create(LocationRequest req) {
        Location parent = req.parentId() == null ? null : activeLocation(req.parentId());
        requireActiveType(req.typeId());
        Location l = new Location();
        l.setParentId(parent == null ? null : parent.getId());
        l.setTypeId(req.typeId());
        String code = normalizeCode(req.code());
        if (code != null) requireFreeCode(code, -1L);
        l.setCode(code);
        l.setName(req.name().trim());
        l.setDepth(parent == null ? 0 : parent.getDepth() + 1);
        repo.saveAndFlush(l);
        l.setPath((parent == null ? "/" : parent.getPath()) + l.getId() + "/");
        if (code == null) l.setCode(autoCode(l.getId()));
        repo.flush();
        audit.created("location", l.getId(), snapshot(l));
        return node(l);
    }

    public LocationNode update(Long id, LocationUpdateRequest req) {
        Location l = activeLocation(id);
        requireActiveType(req.typeId());
        Map<String, Object> before = snapshot(l);
        String code = normalizeCode(req.code());
        if (code != null) requireFreeCode(code, id);
        l.setTypeId(req.typeId()); l.setCode(code == null ? autoCode(id) : code); l.setName(req.name().trim());
        repo.flush();
        audit.updated("location", id, before, snapshot(l));
        return node(l);
    }

    /** Mueve un nodo con todo su subárbol. Los activos no se tocan: siguen apuntando a la misma ubicación. */
    public LocationNode move(Long id, LocationMoveRequest req) {
        Location l = repo.lockById(id).orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + id));
        if (!l.isActive()) throw new BusinessException("LOCATION_INACTIVE", "La ubicación está desactivada");
        Location newParent = req.newParentId() == null ? null : repo.lockById(req.newParentId()).orElseThrow(() -> new NotFoundException("Destino no encontrado"));
        if (newParent != null) {
            if (!newParent.isActive()) throw new BusinessException("LOCATION_INACTIVE", "El destino está desactivado");
            if (newParent.getPath().startsWith(l.getPath()))
                throw new BusinessException("LOCATION_CYCLE", "No se puede mover una ubicación dentro de sí misma o de sus descendientes");
        }
        Map<String, Object> before = snapshot(l);
        String oldPrefix = l.getPath();
        String newPrefix = (newParent == null ? "/" : newParent.getPath()) + l.getId() + "/";
        int delta = (newParent == null ? 0 : newParent.getDepth() + 1) - l.getDepth();
        Long newParentId = newParent == null ? null : newParent.getId();
        if (!Objects.equals(newParentId, l.getParentId())) {
            l.setParentId(newParentId);
            repo.flush();                                    // aplica parent_id (y valida unicidad entre hermanos)
            repo.rewriteSubtree(oldPrefix, newPrefix, delta);
        }
        Location fresh = repo.findById(id).orElseThrow();
        audit.updated("location", id, before, snapshot(fresh));
        return node(fresh);
    }

    /** Agrega "Nivel N+1 … N+count" dentro de un estante, de una vez: el 3D dibuja una repisa por nivel. */
    public List<LocationNode> addLevels(Long id, LevelsRequest req) {
        Location shelf = activeLocation(id);
        LocationType nivel = types.findByCode("NIVEL").filter(LocationType::isActive)
                .orElseThrow(() -> new BusinessException("LOCATION_TYPE_INVALID", "Falta el tipo de ubicación Nivel: actívelo o créelo"));
        int last = repo.findByParentIdAndActiveTrue(id).stream().map(Location::getName)
                .map(n -> n.matches("(?i)nivel\\s+(\\d+)") ? Integer.parseInt(n.replaceAll("\\D+", "")) : 0).max(Integer::compare).orElse(0);
        List<LocationNode> out = new ArrayList<>();
        for (int i = 1; i <= req.count(); i++)
            out.add(create(new LocationRequest(shelf.getId(), nivel.getId(), null, "Nivel " + (last + i))));
        return out;
    }

    /** Guarda dónde está un rack en el plano 3D (modo "Editar plano"). */
    public LocationNode layout(Long id, LayoutRequest req) {
        Location l = activeLocation(id);
        Map<String, Object> before = new LinkedHashMap<>();
        before.put("x", l.getPosX()); before.put("z", l.getPosZ()); before.put("rotY", l.getRotY());
        l.setPosX(java.math.BigDecimal.valueOf(req.x()).setScale(2, java.math.RoundingMode.HALF_UP));
        l.setPosZ(java.math.BigDecimal.valueOf(req.z()).setScale(2, java.math.RoundingMode.HALF_UP));
        l.setRotY(java.math.BigDecimal.valueOf(req.rotY()).setScale(1, java.math.RoundingMode.HALF_UP));
        repo.flush();
        audit.updated("location", id, before, Map.of("x", l.getPosX(), "z", l.getPosZ(), "rotY", l.getRotY()));
        return node(l);
    }

    public void deactivate(Long id) {
        Location l = activeLocation(id);
        if (repo.countActiveDescendants(l.getPath(), id) > 0)
            throw new BusinessException("LOCATION_HAS_CHILDREN", "Desactive primero las ubicaciones internas");
        if (repo.countAssetsInSubtree(l.getPath()) > 0)
            throw new BusinessException("LOCATION_HAS_ASSETS", "La ubicación contiene herramientas: trasládelas primero");
        l.setActive(false);
        repo.flush();
        audit.other("location", id, "DEACTIVATE", Map.of("name", l.getName()));
    }

    @Transactional(readOnly = true)
    public List<LocationTypeResponse> types() { return types.findByActiveTrueOrderByName().stream().map(this::typeDto).toList(); }

    @Transactional(readOnly = true)
    public List<LocationTypeResponse> allTypes() { return types.findAllByOrderByName().stream().map(this::typeDto).toList(); }

    public LocationTypeResponse createType(LocationTypeRequest req) {
        String name = req.name().trim();
        if (types.existsByNameIgnoreCase(name)) throw new BusinessException("LOCATION_TYPE_EXISTS", "Ya existe un tipo con ese nombre");
        LocationType t = new LocationType();
        t.setCode(uniqueCode(name)); t.setName(name);
        types.save(t);
        audit.created("location_type", t.getId(), Map.of("code", t.getCode(), "name", t.getName()));
        return typeDto(t);
    }

    public LocationTypeResponse renameType(Long id, LocationTypeRequest req) {
        LocationType t = types.findById(id).orElseThrow(() -> new NotFoundException("Tipo de ubicación no encontrado: " + id));
        String name = req.name().trim();
        if (types.existsByNameIgnoreCaseAndIdNot(name, id)) throw new BusinessException("LOCATION_TYPE_EXISTS", "Ya existe un tipo con ese nombre");
        audit.updated("location_type", id, Map.of("name", t.getName()), Map.of("name", name));
        t.setName(name);   // el código interno no cambia: otros datos pueden referirse a él
        types.flush();
        return typeDto(t);
    }

    /** Un tipo en uso no se desactiva: dejaría ubicaciones con un tipo que ya no se puede elegir. */
    public LocationTypeResponse setTypeActive(Long id, boolean active) {
        LocationType t = types.findById(id).orElseThrow(() -> new NotFoundException("Tipo de ubicación no encontrado: " + id));
        if (!active && repo.countByTypeIdAndActiveTrue(id) > 0)
            throw new BusinessException("LOCATION_TYPE_IN_USE", "Hay ubicaciones que usan este tipo: cámbieles el tipo o desactívelas primero");
        if (t.isActive() != active) {
            audit.updated("location_type", id, Map.of("active", t.isActive()), Map.of("active", active));
            t.setActive(active);
            types.flush();
        }
        return typeDto(t);
    }

    private LocationTypeResponse typeDto(LocationType t) {
        return new LocationTypeResponse(t.getId(), t.getCode(), t.getName(), t.isActive(), repo.countByTypeIdAndActiveTrue(t.getId()));
    }

    /** "Estante metálico" -> ESTANTE_METALICO (con sufijo _2, _3… si ya existe). */
    private String uniqueCode(String name) {
        String base = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase().replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (base.length() < 2) base = "TIPO";
        base = base.length() > 26 ? base.substring(0, 26) : base;
        String code = base;
        for (int i = 2; types.existsByCode(code); i++) code = base + "_" + i;
        return code;
    }

    @Transactional(readOnly = true)
    public LocationDetail detail(Long id) { return details(List.of(id)).stream().findFirst().orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + id)); }

    @Transactional(readOnly = true)
    public LocationDetail lookup(String scanned) {
        String s = scanned == null ? "" : scanned.trim();
        Optional<Location> l;
        try { l = repo.findByPublicId(java.util.UUID.fromString(s)); } catch (IllegalArgumentException notUuid) { l = repo.findByCodeIgnoreCase(s); }
        return detail(l.filter(Location::isActive).orElseThrow(() -> new NotFoundException("No hay una ubicación con ese código")).getId());
    }

    @Transactional(readOnly = true)
    public List<LocationDetail> details(Collection<Long> ids) {
        List<Location> list = repo.findAllById(ids);
        Set<Long> ancestors = new HashSet<>();
        list.forEach(l -> Arrays.stream(l.getPath().split("/")).filter(x -> !x.isEmpty()).forEach(x -> ancestors.add(Long.valueOf(x))));
        Map<Long, String> names = new HashMap<>();
        repo.findAllById(ancestors).forEach(a -> names.put(a.getId(), a.getName()));
        Map<Long, String> typeNames = new HashMap<>();
        types.findAll().forEach(t -> typeNames.put(t.getId(), t.getName()));
        Map<Long, LocationDetail> byId = new HashMap<>();
        for (Location l : list) {
            String path = Arrays.stream(l.getPath().split("/")).filter(x -> !x.isEmpty()).map(x -> names.get(Long.valueOf(x))).filter(Objects::nonNull).collect(java.util.stream.Collectors.joining(" › "));
            byId.put(l.getId(), new LocationDetail(l.getId(), l.getPublicId(), l.getCode(), l.getName(), typeNames.get(l.getTypeId()), l.getParentId(), path, repo.countAssetsInSubtree(l.getPath())));
        }
        return ids.stream().map(byId::get).filter(Objects::nonNull).toList();   // en el orden pedido
    }

    // ---- helpers ----
    /** Códigos en mayúsculas y sin espacios: se leen igual en la etiqueta, en el lector de mano y al teclearlos. */
    private static String normalizeCode(String code) {
        String c = blankToNull(code);
        return c == null ? null : c.toUpperCase().replaceAll("\\s+", "-");
    }
    private void requireFreeCode(String code, Long id) {
        if (repo.existsByCodeIgnoreCaseAndIdNot(code, id)) throw new BusinessException("LOCATION_CODE_TAKEN", "Ya hay otra ubicación con el código " + code);
    }
    /** Sin código propio, cada ubicación recibe UBI-0001, UBI-0002…: así toda etiqueta tiene algo corto que leer o teclear. */
    private String autoCode(Long id) {
        String base = "UBI-%04d".formatted(id), code = base;
        for (int i = 2; repo.existsByCodeIgnoreCaseAndIdNot(code, id); i++) code = base + "-" + i;
        return code;
    }
    private Location activeLocation(Long id) {
        Location l = repo.findById(id).orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + id));
        if (!l.isActive()) throw new BusinessException("LOCATION_INACTIVE", "La ubicación está desactivada");
        return l;
    }
    private void requireActiveType(Long typeId) {
        if (!types.findById(typeId).map(LocationType::isActive).orElse(false)) throw new BusinessException("LOCATION_TYPE_INVALID", "Tipo de ubicación inválido");
    }
    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    private LocationNode node(Location l) {
        LocationType t = types.findById(l.getTypeId()).orElseThrow();
        return LocationNode.of(l, t.getCode(), t.getName(), repo.countAssetsInSubtree(l.getPath()));
    }
    private Map<String, Object> snapshot(Location l) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", l.getName()); m.put("code", l.getCode()); m.put("typeId", l.getTypeId()); m.put("parentId", l.getParentId()); m.put("path", l.getPath());
        return m;
    }
}
