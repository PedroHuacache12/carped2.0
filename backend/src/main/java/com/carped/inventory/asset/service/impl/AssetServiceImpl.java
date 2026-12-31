package com.carped.inventory.asset.service.impl;

import com.carped.inventory.asset.dto.*;
import com.carped.inventory.asset.model.*;
import com.carped.inventory.asset.repository.*;
import com.carped.inventory.asset.service.AssetService;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.exception.OperationRejectedException;
import com.carped.inventory.common.exception.OperationRejectedException.Failure;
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
        return new PageResponse<>(dtos(p.getContent()), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AssetResponse get(Long id) { return dto(find(id)); }

    @Transactional(readOnly = true)
    public AssetResponse getByPublicId(UUID publicId) {
        return dto(assets.findByPublicId(publicId).orElseThrow(() -> new NotFoundException("Herramienta no encontrada")));
    }

    public AssetResponse create(AssetRequest req) {
        requireActiveCategory(req.categoryId());
        Location loc = req.locationId() == null ? null : activeLocation(req.locationId());
        Asset a = new Asset();
        copy(a, req);
        a.setCurrentLocationId(loc == null ? null : loc.getId());
        a.setCreatedBy(current.id());
        assets.saveAndFlush(a);
        record(a, "REGISTRO", null, a.getCurrentLocationId(), null, a.getStatus().name(), null);
        audit.created("asset", a.getId(), snapshot(a));
        return dto(a);
    }

    public List<AssetResponse> createBatch(BatchRequest req) {
        AssetRequest r = req.asset();
        if (req.quantity() > 1 && r.serialNumber() != null && !r.serialNumber().isBlank())
            throw new BusinessException("SERIAL_WITH_QUANTITY", "Una serie identifica a una sola unidad: registre las unidades con serie una por una");
        List<AssetResponse> out = new ArrayList<>();
        for (int i = 0; i < req.quantity(); i++) out.add(create(r));   // ponytail: N inserts + dto por unidad; máx. 100, suficiente
        return out;
    }

    public AssetResponse update(Long id, AssetRequest req) {
        Asset a = find(id);
        if (a.getStatus() == AssetStatus.BAJA) throw new BusinessException("ASSET_RETIRED", "Una herramienta de baja no se puede modificar: reactívela primero");
        if (!a.getCategoryId().equals(req.categoryId())) requireActiveCategory(req.categoryId());
        Map<String, Object> before = snapshot(a);
        copy(a, req);
        assets.flush();
        audit.updated("asset", id, before, snapshot(a));
        return dto(a);
    }

    public List<AssetResponse> move(MoveRequest req) {
        Location dest = activeLocation(req.toLocationId());
        Set<Long> ids = new LinkedHashSet<>(req.assetIds());
        List<Asset> list = assets.lockAllOrdered(ids);   // dos personas moviendo lo mismo a la vez se esperan, no se pisan
        if (list.size() != ids.size()) throw new NotFoundException("Alguna de las herramientas no existe");
        List<Failure> failures = list.stream().filter(a -> a.getStatus() == AssetStatus.BAJA)
                .map(a -> new Failure(a.getId(), a.getCode(), "ASSET_RETIRED", a.getCode() + " está de baja")).toList();
        if (!failures.isEmpty()) throw new OperationRejectedException(failures);
        for (Asset a : list) {
            if (dest.getId().equals(a.getCurrentLocationId())) continue;   // ya estaba ahí: nada que registrar
            record(a, "MOVIMIENTO", a.getCurrentLocationId(), dest.getId(), null, null, req.notes());
            a.setCurrentLocationId(dest.getId());
        }
        return dtos(list);
    }

    public AssetResponse changeStatus(Long id, StatusRequest req) {
        Asset a = assets.lockAllOrdered(List.of(id)).stream().findFirst().orElseThrow(() -> new NotFoundException("Herramienta no encontrada: " + id));
        if (a.getStatus() == req.status()) throw new BusinessException("SAME_STATUS", "La herramienta ya está en ese estado");
        record(a, "CAMBIO_ESTADO", null, null, a.getStatus().name(), req.status().name(), req.notes());
        a.setStatus(req.status());
        return dto(a);
    }

    @Transactional(readOnly = true)
    public List<TimelineEntry> timeline(Long id) { find(id); return timelineRepo.forAsset(id); }

    // ---------------- helpers ----------------
    private Asset find(Long id) { return assets.findById(id).orElseThrow(() -> new NotFoundException("Herramienta no encontrada: " + id)); }

    private Location activeLocation(Long id) {
        return locations.findById(id).filter(Location::isActive)
                .orElseThrow(() -> new BusinessException("LOCATION_INVALID", "La ubicación no existe o está desactivada"));
    }

    private void requireActiveCategory(Long id) {
        if (!categories.findById(id).map(AssetCategory::isActive).orElse(false)) throw new BusinessException("CATEGORY_INVALID", "La categoría no existe o está desactivada");
    }

    private void record(Asset a, String type, Long from, Long to, String before, String after, String notes) {
        AssetMovement m = new AssetMovement();
        m.setAssetId(a.getId()); m.setType(type); m.setPerformedBy(current.id());
        m.setFromLocationId(from); m.setToLocationId(to); m.setStatusBefore(before); m.setStatusAfter(after);
        m.setNotes(notes == null || notes.isBlank() ? null : notes.trim());
        movements.save(m);
    }

    private void copy(Asset a, AssetRequest r) {
        a.setName(r.name().trim()); a.setDescription(r.description()); a.setCategoryId(r.categoryId());
        a.setBrand(r.brand()); a.setModel(r.model()); a.setSerialNumber(r.serialNumber());
        a.setAcquiredOn(r.acquiredOn()); a.setSupplier(r.supplier()); a.setAcquisitionCost(r.acquisitionCost());
        a.setNotes(r.notes());
    }

    private Map<String, Object> snapshot(Asset a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", a.getName()); m.put("description", a.getDescription()); m.put("categoryId", a.getCategoryId());
        m.put("brand", a.getBrand()); m.put("model", a.getModel()); m.put("serialNumber", a.getSerialNumber());
        m.put("acquiredOn", a.getAcquiredOn()); m.put("supplier", a.getSupplier());
        m.put("acquisitionCost", a.getAcquisitionCost() == null ? null : a.getAcquisitionCost().stripTrailingZeros().toPlainString());
        m.put("notes", a.getNotes());
        return m;
    }

    private AssetResponse dto(Asset a) { return dtos(List.of(a)).get(0); }

    /** Arma las respuestas resolviendo nombres en lote (sin consultas por fila). */
    private List<AssetResponse> dtos(List<Asset> list) {
        if (list.isEmpty()) return List.of();
        Collection<Long> ids = list.stream().map(Asset::getId).toList();
        Map<Long, String> categoryNames = categories.findAllById(list.stream().map(Asset::getCategoryId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(AssetCategory::getId, AssetCategory::getName));
        Set<Long> locationIds = list.stream().map(Asset::getCurrentLocationId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Location> byId = new HashMap<>();
        locations.findAllById(locationIds).forEach(l -> byId.put(l.getId(), l));
        Set<Long> ancestors = new HashSet<>();
        byId.values().forEach(l -> Arrays.stream(l.getPath().split("/")).filter(s -> !s.isEmpty()).forEach(s -> ancestors.add(Long.valueOf(s))));
        locations.findAllById(ancestors).forEach(l -> byId.put(l.getId(), l));
        Map<Long, Long> photos = attachments.findLatestImages("ASSET", ids).stream()
                .collect(Collectors.toMap(AttachmentRepository.OwnerImage::getOwnerId, AttachmentRepository.OwnerImage::getId));
        List<AssetResponse> out = new ArrayList<>();
        for (Asset a : list) {
            Location loc = a.getCurrentLocationId() == null ? null : byId.get(a.getCurrentLocationId());
            String locPath = loc == null ? null : Arrays.stream(loc.getPath().split("/")).filter(s -> !s.isEmpty())
                    .map(s -> byId.get(Long.valueOf(s))).filter(Objects::nonNull).map(Location::getName).collect(Collectors.joining(" › "));
            out.add(new AssetResponse(a.getId(), a.getPublicId(), a.getCode(), a.getName(), a.getDescription(), a.getCategoryId(),
                    categoryNames.get(a.getCategoryId()), a.getBrand(), a.getModel(), a.getSerialNumber(), a.getAcquiredOn(), a.getSupplier(),
                    a.getAcquisitionCost(), a.getStatus(), a.getCurrentLocationId(), loc == null ? null : loc.getName(),
                    loc == null ? null : loc.getCode(), locPath, a.getNotes(), photos.get(a.getId())));
        }
        return out;
    }
}
