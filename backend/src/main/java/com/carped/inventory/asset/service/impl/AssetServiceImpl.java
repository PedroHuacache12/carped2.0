package com.carped.inventory.asset.service.impl;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.asset.model.*;
import com.carped.inventory.asset.repository.*;
import com.carped.inventory.asset.service.AssetService;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.location.model.Location;
import com.carped.inventory.location.repository.LocationRepository;
import com.carped.inventory.storage.repository.AttachmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor @Transactional
public class AssetServiceImpl implements AssetService {
    private final AssetRepository assets;
    private final AssetCategoryRepository categories;
    private final LocationRepository locations;
    private final AssetMovementRepository movements;
    private final AssetTimelineRepository timelineRepo;
    private final AttachmentRepository attachments;
    private final AuditService audit;
    private final CurrentUser current;

    @Transactional(readOnly = true)
    public PageResponse<AssetResponse> search(String q, Long categoryId, Long locationId, String status, int page, int size) {
        String locationPath = locationId == null ? null
                : locations.findById(locationId).orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + locationId)).getPath();
        String text = q == null || q.isBlank() ? null : q.trim();
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        Page<Asset> p = assets.search(text, categoryId, locationPath, st, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        List<AssetResponse> items = dtos(p.getContent());
        return new PageResponse<>(items, p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AssetResponse get(Long id) { return dtos(List.of(find(id))).get(0); }

    @Transactional(readOnly = true)
    public AssetResponse getByPublicId(UUID publicId) {
        return dtos(List.of(assets.findByPublicId(publicId).orElseThrow(() -> new NotFoundException("Herramienta no encontrada")))).get(0);
    }

    public AssetResponse create(AssetRequest req) {
        requireActiveCategory(req.categoryId());
        Location loc = req.locationId() == null ? null : locations.findById(req.locationId()).filter(Location::isActive)
                .orElseThrow(() -> new BusinessException("LOCATION_INVALID", "La ubicación inicial no existe o está desactivada"));
        Asset a = new Asset();
        copy(a, req);
        a.setCurrentLocationId(loc == null ? null : loc.getId());
        a.setCreatedBy(current.id());
        assets.saveAndFlush(a);

        AssetMovement m = new AssetMovement();            // evento inicial del libro mayor
        m.setAssetId(a.getId()); m.setType("REGISTRO"); m.setPerformedBy(current.id());
        m.setToLocationId(a.getCurrentLocationId()); m.setConditionAfter(a.getPhysicalCondition().name());
        movements.save(m);

        audit.created("asset", a.getId(), snapshot(a));
        return dtos(List.of(a)).get(0);
    }

    public AssetResponse update(Long id, AssetRequest req) {
        Asset a = find(id);
        if (a.getLifecycleStatus() == LifecycleStatus.BAJA) throw new BusinessException("ASSET_RETIRED", "Una herramienta dada de baja no se puede modificar");
        if (!a.getCategoryId().equals(req.categoryId())) requireActiveCategory(req.categoryId());
        Map<String, Object> before = snapshot(a);
        copy(a, req);
        assets.flush();
        audit.updated("asset", id, before, snapshot(a));
        return dtos(List.of(a)).get(0);
    }

    @Transactional(readOnly = true)
    public List<TimelineEntry> timeline(Long id) { find(id); return timelineRepo.forAsset(id); }

    // ---------------- helpers ----------------
    private Asset find(Long id) { return assets.findById(id).orElseThrow(() -> new NotFoundException("Herramienta no encontrada: " + id)); }

    private void requireActiveCategory(Long id) {
        if (!categories.findById(id).map(AssetCategory::isActive).orElse(false)) throw new BusinessException("CATEGORY_INVALID", "La categoría no existe o está desactivada");
    }

    private void copy(Asset a, AssetRequest r) {
        a.setName(r.name().trim()); a.setDescription(r.description()); a.setCategoryId(r.categoryId());
        a.setBrand(r.brand()); a.setModel(r.model()); a.setSerialNumber(r.serialNumber());
        a.setAcquiredOn(r.acquiredOn()); a.setSupplier(r.supplier()); a.setAcquisitionCost(r.acquisitionCost());
        if (r.physicalCondition() != null) a.setPhysicalCondition(r.physicalCondition());
        a.setNotes(r.notes());
    }

    private Map<String, Object> snapshot(Asset a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.getName()); m.put("description", a.getDescription()); m.put("categoryId", a.getCategoryId());
        m.put("brand", a.getBrand()); m.put("model", a.getModel()); m.put("serialNumber", a.getSerialNumber());
        m.put("acquiredOn", a.getAcquiredOn()); m.put("supplier", a.getSupplier());
        m.put("acquisitionCost", a.getAcquisitionCost() == null ? null : a.getAcquisitionCost().stripTrailingZeros().toPlainString());
        m.put("physicalCondition", a.getPhysicalCondition().name()); m.put("notes", a.getNotes());
        return m;
    }

    /** Arma las respuestas resolviendo nombres en lote (sin consultas por fila). */
    private List<AssetResponse> dtos(List<Asset> list) {
        if (list.isEmpty()) return List.of();
        Collection<Long> ids = list.stream().map(Asset::getId).toList();
        Map<Long, String> categoryNames = categories.findAllById(list.stream().map(Asset::getCategoryId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AssetCategory::getId, AssetCategory::getName));
        Map<Long, AssetRepository.OpenCustody> custody = assets.openCustodies(ids).stream().collect(Collectors.toMap(AssetRepository.OpenCustody::getAssetId, Function.identity()));

        Set<Long> locationIds = new HashSet<>();
        list.forEach(a -> { if (a.getCurrentLocationId() != null) locationIds.add(a.getCurrentLocationId()); });
        Map<Long, Location> byId = new HashMap<>();
        locations.findAllById(locationIds).forEach(l -> byId.put(l.getId(), l));
        Set<Long> ancestors = new HashSet<>();
        byId.values().forEach(l -> Arrays.stream(l.getPath().split("/")).filter(s -> !s.isEmpty()).forEach(s -> ancestors.add(Long.valueOf(s))));
        locations.findAllById(ancestors).forEach(l -> byId.put(l.getId(), l));

        Map<Long, Long> photos = attachments.findLatestImages("ASSET", ids).stream().collect(Collectors.toMap(AttachmentRepository.OwnerImage::getOwnerId, AttachmentRepository.OwnerImage::getId));

        List<AssetResponse> out = new ArrayList<>();
        for (Asset a : list) {
            AssetRepository.OpenCustody c = custody.get(a.getId());
            String operational = a.getLifecycleStatus() != LifecycleStatus.ACTIVO ? a.getLifecycleStatus().name() : c != null ? "ASIGNADO" : "DISPONIBLE";
            Location loc = a.getCurrentLocationId() == null ? null : byId.get(a.getCurrentLocationId());
            String locPath = loc == null ? null : Arrays.stream(loc.getPath().split("/")).filter(s -> !s.isEmpty())
                    .map(s -> byId.get(Long.valueOf(s))).filter(Objects::nonNull).map(Location::getName).collect(Collectors.joining(" › "));
            Long photo = photos.get(a.getId());
            out.add(new AssetResponse(a.getId(), a.getPublicId(), a.getCode(), a.getName(), a.getDescription(), a.getCategoryId(),
                    categoryNames.get(a.getCategoryId()), a.getBrand(), a.getModel(), a.getSerialNumber(), a.getAcquiredOn(), a.getSupplier(),
                    a.getAcquisitionCost(), a.getPhysicalCondition(), a.getLifecycleStatus(), operational,
                    a.getCurrentLocationId(), loc == null ? null : loc.getName(), locPath,
                    c == null ? null : c.getEmployeeId(), c == null ? null : c.getEmployeeName(), c == null ? null : c.getKind(),
                    a.getNotes(), photo));
        }
        return out;
    }
}
