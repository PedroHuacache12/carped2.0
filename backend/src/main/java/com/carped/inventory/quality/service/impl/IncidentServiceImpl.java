package com.carped.inventory.quality.service.impl;

import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.model.AssetMovement;
import com.carped.inventory.asset.model.LifecycleStatus;
import com.carped.inventory.asset.model.PhysicalCondition;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.custody.model.CustodyAssignment;
import com.carped.inventory.custody.model.Enums.*;
import com.carped.inventory.custody.model.OperationDocument;
import com.carped.inventory.custody.repository.CustodyAssignmentRepository;
import com.carped.inventory.custody.repository.OperationDocumentRepository;
import com.carped.inventory.location.model.Location;
import com.carped.inventory.location.repository.LocationRepository;
import com.carped.inventory.quality.dto.Requests.*;
import com.carped.inventory.quality.dto.Responses.*;
import com.carped.inventory.quality.model.Incident;
import com.carped.inventory.quality.model.Inspection;
import com.carped.inventory.quality.repository.*;
import com.carped.inventory.quality.service.IncidentService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service @RequiredArgsConstructor @Transactional
class IncidentServiceImpl implements IncidentService {
    private final LedgerWriter ledger;
    private final MaintenanceOps maintenance;
    private final IncidentRepository incidents;
    private final InspectionRepository inspections;
    private final MaintenanceOrderRepository orders;
    private final CustodyAssignmentRepository custodies;
    private final OperationDocumentRepository documents;
    private final LocationRepository locations;
    private final QualityQueryRepository queries;
    private final AuditService audit;

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('quality:read')")
    public PageResponse<IncidentResponse> list(String status, String type, Long assetId, int page, int size) {
        var d = queries.incidents(status, type, assetId, page, size);
        return new PageResponse<>(d.items(), page, size, d.total(), (int) Math.ceil(d.total() / (double) size));
    }

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('quality:read')")
    public IncidentResponse get(Long id) {
        IncidentResponse r = queries.incident(id);
        if (r == null) throw new NotFoundException("Incidente no encontrado: " + id);
        return r;
    }

    // ------------------------------------------------------------ reportar

    @Override @PreAuthorize("hasAuthority('incident:report')")
    public IncidentResponse report(IncidentReport req) {
        Asset a = ledger.lock(req.assetId());
        if (incidents.existsByAssetIdAndStatus(a.getId(), "ABIERTO"))
            throw new BusinessException("INCIDENT_OPEN", a.getCode() + " ya tiene un incidente abierto: evalúelo primero");
        Optional<CustodyAssignment> cust = ledger.openCustody(a.getId());
        Incident i = new Incident();
        i.setAssetId(a.getId()); i.setType(req.type()); i.setDescription(req.description().trim()); i.setReportedBy(ledger.user.id());
        cust.ifPresent(c -> { i.setEmployeeId(c.getEmployeeId()); i.setCustodyAssignmentId(c.getId()); i.setWorkOrderId(c.getWorkOrderId()); });

        if (req.type().equals("DANO")) {
            if (a.getLifecycleStatus() != LifecycleStatus.ACTIVO)
                throw new BusinessException("ASSET_NOT_ACTIVE", a.getCode() + " no está operativa (" + a.getLifecycleStatus() + ")");
            AssetMovement m = ledger.draft(a, "DANO", i.getDescription());
            m.setConditionAfter(PhysicalCondition.DANADO.name());
            cust.ifPresent(c -> { m.setEmployeeId(c.getEmployeeId()); m.setCustodyAssignmentId(c.getId()); m.setWorkOrderId(c.getWorkOrderId()); });
            ledger.save(m);
            a.setPhysicalCondition(PhysicalCondition.DANADO);
            a.setLifecycleStatus(LifecycleStatus.FUERA_DE_SERVICIO);
        } else {
            if (a.getLifecycleStatus() == LifecycleStatus.PERDIDO || a.getLifecycleStatus() == LifecycleStatus.BAJA)
                throw new BusinessException("ASSET_NOT_ACTIVE", a.getCode() + " ya está " + a.getLifecycleStatus());
            if (orders.existsByAssetIdAndStatus(a.getId(), "ABIERTA"))
                throw new BusinessException("MAINTENANCE_OPEN", a.getCode() + " tiene mantenimiento abierto: ciérrelo o cancélelo antes");
            AssetMovement m = ledger.draft(a, "PERDIDA", i.getDescription());
            m.setToLocationId(null);
            cust.ifPresent(c -> { m.setEmployeeId(c.getEmployeeId()); m.setFromCustodianId(c.getEmployeeId()); m.setCustodyAssignmentId(c.getId()); m.setWorkOrderId(c.getWorkOrderId()); });
            cust.ifPresent(c -> closeAsLost(c, a));
            ledger.save(m);
            a.setLifecycleStatus(LifecycleStatus.PERDIDO);
            a.setCurrentLocationId(null); a.setInTransitToId(null);
        }
        incidents.saveAndFlush(i);
        audit.other("incident", i.getId(), "CREATE", Map.of("assetId", a.getId(), "type", i.getType()));
        return queries.incident(i.getId());
    }

    /** La custodia se cierra como PERDIDA conservando al último custodio; el comprobante de ajuste la respalda. */
    private void closeAsLost(CustodyAssignment c, Asset a) {
        OperationDocument d = new OperationDocument();
        d.setType(OperationType.AJUSTE); d.setStatus(OperationStatus.CONFIRMADO); d.setCreatedBy(ledger.user.id());
        d.setNotes("Pérdida de " + a.getCode());
        d.setNumber("AJU-%d-%06d".formatted(LocalDate.now().getYear(), documents.nextNumber()));
        documents.saveAndFlush(d);
        c.setStatus(CustodyStatus.CERRADA); c.setClosedAt(OffsetDateTime.now()); c.setClosedReason(ClosedReason.PERDIDA);
        c.setClosingDocumentId(d.getId()); c.setReceivedBy(ledger.user.id());
        custodies.saveAndFlush(c);
    }

    // ------------------------------------------------------------ evaluar

    @Override @PreAuthorize("hasAuthority('inspection:write')")
    public IncidentResponse evaluate(Long id, Evaluate req) {
        Incident i = incidents.findById(id).orElseThrow(() -> new NotFoundException("Incidente no encontrado: " + id));
        if (!i.getStatus().equals("ABIERTO")) throw new BusinessException("INCIDENT_CLOSED", "El incidente ya fue resuelto");
        Asset a = ledger.lock(i.getAssetId());
        String d = req.decision();
        boolean damage = i.getType().equals("DANO");
        if (!(damage ? Set.of("APTO", "MANTENIMIENTO", "BAJA") : Set.of("HALLAZGO", "BAJA")).contains(d))
            throw new BusinessException("INVALID_DECISION", "Decisión " + d + " no válida para un incidente de " + i.getType());
        if (d.equals("BAJA") && !ledger.user.has("asset:retire")) throw new AccessDeniedException("Dar de baja requiere permiso de administrador");

        boolean returnsToService = d.equals("APTO") || d.equals("HALLAZGO");
        PhysicalCondition found = req.conditionFound() != null ? req.conditionFound() : returnsToService ? PhysicalCondition.REGULAR : a.getPhysicalCondition();
        if (returnsToService && found == PhysicalCondition.DANADO) throw new BusinessException("INVALID_CONDITION", "Una herramienta apta no puede quedar como DANADO");
        if ((d.equals("MANTENIMIENTO") || d.equals("BAJA")) && ledger.openCustody(a.getId()).isPresent())
            throw new BusinessException("ASSET_IN_CUSTODY", a.getCode() + " está en custodia: devuélvala al almacén antes de esta decisión");
        Location dest = null;
        if (d.equals("HALLAZGO")) {
            if (req.locationId() == null) throw new BusinessException("LOCATION_REQUIRED", "Indique dónde apareció la herramienta");
            dest = locations.findById(req.locationId()).orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + req.locationId()));
            if (!dest.isActive()) throw new BusinessException("LOCATION_INACTIVE", "La ubicación está inactiva");
        }

        Inspection ins = new Inspection();
        ins.setAssetId(a.getId()); ins.setIncidentId(i.getId()); ins.setInspectedBy(ledger.user.id()); ins.setConditionFound(found.name()); ins.setNotes(req.notes());
        ins.setResult(switch (d) { case "APTO", "HALLAZGO" -> "APTO"; case "MANTENIMIENTO" -> "REQUIERE_MANTENIMIENTO"; default -> "NO_APTO"; });
        inspections.saveAndFlush(ins);
        AssetMovement im = ledger.draft(a, "INSPECCION", "Evaluación de incidente #" + i.getId());
        im.setConditionAfter(found.name());
        ledger.save(im);
        a.setPhysicalCondition(found);

        switch (d) {
            case "APTO" -> a.setLifecycleStatus(LifecycleStatus.ACTIVO);
            case "MANTENIMIENTO" -> maintenance.open(a, "CORRECTIVO", i.getId(), req.notes() != null && !req.notes().isBlank() ? req.notes() : i.getDescription(), null);
            case "BAJA" -> { ledger.save(ledger.draft(a, "BAJA", req.notes())); a.setLifecycleStatus(LifecycleStatus.BAJA); }
            default -> {   // HALLAZGO
                AssetMovement hm = ledger.draft(a, "HALLAZGO", req.notes());
                hm.setFromLocationId(null); hm.setToLocationId(req.locationId());
                ledger.save(hm);
                a.setCurrentLocationId(req.locationId()); a.setLifecycleStatus(LifecycleStatus.ACTIVO);
            }
        }
        i.setStatus("CERRADO"); i.setDecision(d); i.setResolution(req.notes()); i.setResolvedBy(ledger.user.id());
        i.setResolvedAt(OffsetDateTime.now()); i.setInspectionId(ins.getId());
        incidents.flush();
        audit.other("incident", id, "OTHER", Map.of("decision", d));
        return queries.incident(id);
    }

    // ------------------------------------------------------------ baja e inspecciones

    @Override @PreAuthorize("hasAuthority('asset:retire')")
    public void retire(Long assetId, Retire req) {
        Asset a = ledger.lock(assetId);
        if (a.getLifecycleStatus() == LifecycleStatus.BAJA) throw new BusinessException("ALREADY_RETIRED", a.getCode() + " ya está dada de baja");
        if (ledger.openCustody(a.getId()).isPresent()) throw new BusinessException("ASSET_IN_CUSTODY", a.getCode() + " está en custodia: devuélvala primero");
        if (incidents.existsByAssetIdAndStatus(a.getId(), "ABIERTO")) throw new BusinessException("INCIDENT_OPEN", a.getCode() + " tiene un incidente abierto: resuélvalo (decisión BAJA)");
        if (orders.existsByAssetIdAndStatus(a.getId(), "ABIERTA")) throw new BusinessException("MAINTENANCE_OPEN", a.getCode() + " tiene mantenimiento abierto");
        ledger.save(ledger.draft(a, "BAJA", req.reason()));
        a.setLifecycleStatus(LifecycleStatus.BAJA);
        audit.other("asset", a.getId(), "OTHER", Map.of("retired", req.reason()));
    }

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('quality:read')")
    public PageResponse<InspectionResponse> inspections(Long assetId, int page, int size) {
        var d = queries.inspections(assetId, page, size);
        return new PageResponse<>(d.items(), page, size, d.total(), (int) Math.ceil(d.total() / (double) size));
    }

    @Override @PreAuthorize("hasAuthority('inspection:write')")
    public InspectionResponse inspect(InspectionRequest req) {
        Asset a = ledger.lock(req.assetId());
        if (a.getLifecycleStatus() == LifecycleStatus.BAJA || a.getLifecycleStatus() == LifecycleStatus.PERDIDO)
            throw new BusinessException("ASSET_NOT_ACTIVE", a.getCode() + " está " + a.getLifecycleStatus() + ": no se inspecciona");
        Inspection ins = new Inspection();
        ins.setAssetId(a.getId()); ins.setInspectedBy(ledger.user.id()); ins.setResult(req.result()); ins.setConditionFound(req.conditionFound().name()); ins.setNotes(req.notes());
        inspections.saveAndFlush(ins);
        AssetMovement m = ledger.draft(a, "INSPECCION", req.result());
        m.setConditionAfter(req.conditionFound().name());
        m.setNotes(req.notes());
        ledger.save(m);
        a.setPhysicalCondition(req.conditionFound());
        if (req.result().equals("NO_APTO") && a.getLifecycleStatus() == LifecycleStatus.ACTIVO) a.setLifecycleStatus(LifecycleStatus.FUERA_DE_SERVICIO);
        return queries.inspection(ins.getId());
    }
}
