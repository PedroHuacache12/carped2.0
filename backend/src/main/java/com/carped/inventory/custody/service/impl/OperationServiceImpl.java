package com.carped.inventory.custody.service.impl;

import com.carped.inventory.asset.model.*;
import com.carped.inventory.asset.repository.AssetMovementRepository;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.exception.OperationRejectedException.Failure;
import com.carped.inventory.custody.dto.Requests.*;
import com.carped.inventory.custody.dto.Responses.Operation;
import com.carped.inventory.custody.model.CustodyAssignment;
import com.carped.inventory.custody.model.Enums.*;
import com.carped.inventory.custody.model.OperationDocument;
import com.carped.inventory.custody.repository.CustodyAssignmentRepository;
import com.carped.inventory.custody.repository.OperationDocumentRepository;
import com.carped.inventory.custody.repository.OperationQueryRepository;
import com.carped.inventory.custody.service.OperationService;
import com.carped.inventory.hr.model.Employee;
import com.carped.inventory.hr.model.EmployeeStatus;
import com.carped.inventory.hr.repository.EmployeeRepository;
import com.carped.inventory.location.model.Location;
import com.carped.inventory.location.repository.LocationRepository;
import com.carped.inventory.project.service.WorkRequestSync;
import com.carped.inventory.quality.service.DamageIntake;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.*;

import static com.carped.inventory.custody.service.impl.OperationSupport.*;

@Service @RequiredArgsConstructor @Transactional
class OperationServiceImpl implements OperationService {
    private final OperationSupport support;
    private final OperationQueryRepository queries;
    private final OperationDocumentRepository documents;
    private final CustodyAssignmentRepository custodies;
    private final AssetMovementRepository movements;
    private final EmployeeRepository employees;
    private final LocationRepository locations;
    private final WorkRequestSync workSync;
    private final DamageIntake damage;

    // ---------------------------------------------------------------- entrega

    @Override @PreAuthorize("hasAuthority('custody:deliver')")
    public Operation deliver(Delivery req, String rawKey) {
        String key = support.requireKey(rawKey);
        var prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Employee emp = activeEmployee(req.employeeId());
        Location dest = req.destinationLocationId() == null ? null : activeLocation(req.destinationLocationId());
        if (req.kind() == CustodyKind.TEMPORAL && req.workOrderId() == null && (req.noWorkReason() == null || req.noWorkReason().isBlank()))
            throw new BusinessException("WORK_REQUIRED", "Un préstamo temporal requiere un trabajo asociado o un motivo");
        if (req.workOrderId() != null && documents.countWorkOrder(req.workOrderId()) == 0)
            throw new NotFoundException("El trabajo " + req.workOrderId() + " no existe");
        if (req.workOrderId() != null) workSync.requireDeliverable(req.workOrderId(), emp.getId());

        List<Asset> assets = support.lock(req.assetIds());
        prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Map<Long, CustodyAssignment> open = support.openCustodiesByAsset(req.assetIds());
        List<Failure> failures = new ArrayList<>();
        for (Asset a : assets) {
            if (open.containsKey(a.getId())) failures.add(fail(a, "ASSET_ALREADY_ASSIGNED", "ya está asignada a otra persona"));
            else if (a.getLifecycleStatus() != LifecycleStatus.ACTIVO) failures.add(fail(a, "ASSET_NOT_AVAILABLE", "no está operativa (" + a.getLifecycleStatus() + ")"));
            else if (a.getInTransitToId() != null) failures.add(fail(a, "ASSET_IN_TRANSIT", "está en tránsito"));
            else if (a.getPhysicalCondition() == PhysicalCondition.DANADO) failures.add(fail(a, "ASSET_DAMAGED", "está dañada"));
        }
        throwIfAny(failures);

        boolean confirmNow = req.confirmNow() == null || req.confirmNow();
        OperationDocument doc = support.newDocument(OperationType.ENTREGA,
                confirmNow ? OperationStatus.CONFIRMADO : OperationStatus.PENDIENTE_CONFIRMACION, key, req.notes());
        OffsetDateTime now = OffsetDateTime.now();
        for (Asset a : assets) {
            CustodyAssignment c = new CustodyAssignment();
            c.setAssetId(a.getId()); c.setEmployeeId(emp.getId()); c.setKind(req.kind());
            c.setWorkOrderId(req.workOrderId()); c.setNoWorkReason(req.noWorkReason());
            c.setDeliveryDocumentId(doc.getId()); c.setDeliveredBy(support.userId()); c.setExpectedReturnAt(req.expectedReturnAt());
            c.setStatus(confirmNow ? CustodyStatus.ACTIVA : CustodyStatus.PENDIENTE_CONFIRMACION);
            if (confirmNow) { c.setAcceptedAt(now); c.setAcceptedMethod(req.acceptedMethod() == null ? AcceptedMethod.STOREKEEPER_ON_BEHALF : req.acceptedMethod()); }
            custodies.save(c);
            workSync.delivered(req.workOrderId(), a.getId(), a.getCategoryId());

            AssetMovement m = support.movement(doc, a, "ENTREGA");
            m.setEmployeeId(emp.getId()); m.setToCustodianId(emp.getId()); m.setCustodyAssignmentId(c.getId()); m.setWorkOrderId(req.workOrderId());
            m.setFromLocationId(a.getCurrentLocationId());
            m.setToLocationId(dest != null ? dest.getId() : a.getCurrentLocationId());
            m.setConditionAfter(a.getPhysicalCondition().name());
            support.save(m);
            if (dest != null) a.setCurrentLocationId(dest.getId());
        }
        return result(doc);
    }

    @Override @PreAuthorize("hasAuthority('custody:deliver')")
    public Operation confirm(Long documentId, Confirm req) {
        OperationDocument doc = documents.findById(documentId).orElseThrow(() -> new NotFoundException("Comprobante no encontrado"));
        if (doc.getType() != OperationType.ENTREGA || doc.getStatus() != OperationStatus.PENDIENTE_CONFIRMACION)
            throw new BusinessException("NOT_PENDING", "El comprobante no está pendiente de confirmación");
        OffsetDateTime now = OffsetDateTime.now();
        for (CustodyAssignment c : custodies.findByDeliveryDocumentId(documentId)) {
            if (c.getStatus() != CustodyStatus.PENDIENTE_CONFIRMACION) continue;
            c.setStatus(CustodyStatus.ACTIVA); c.setAcceptedAt(now);
            c.setAcceptedMethod(req != null && req.acceptedMethod() != null ? req.acceptedMethod() : AcceptedMethod.STOREKEEPER_ON_BEHALF);
        }
        doc.setStatus(OperationStatus.CONFIRMADO);
        return result(doc);
    }

    // -------------------------------------------------------------- devolución

    @Override @PreAuthorize("hasAuthority('custody:receive')")
    public Operation returnAssets(Return req, String rawKey) {
        String key = support.requireKey(rawKey);
        var prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Location dest = activeLocation(req.destinationLocationId());
        Map<Long, ReturnItem> items = new LinkedHashMap<>();
        for (ReturnItem i : req.items()) items.put(i.assetId(), i);
        if (items.size() != req.items().size()) throw new BusinessException("DUPLICATE_ASSET", "Hay herramientas repetidas en la operación");

        List<Asset> assets = support.lock(new ArrayList<>(items.keySet()));
        prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Map<Long, CustodyAssignment> open = support.openCustodiesByAsset(items.keySet());
        List<Failure> failures = new ArrayList<>();
        Map<Long, PhysicalCondition> after = new HashMap<>();
        for (Asset a : assets) {
            CustodyAssignment c = open.get(a.getId());
            if (c == null) { failures.add(fail(a, "ASSET_NOT_ASSIGNED", "no tiene una custodia abierta")); continue; }
            if (req.returnedByEmployeeId() != null && !req.returnedByEmployeeId().equals(c.getEmployeeId()))
                failures.add(fail(a, "WRONG_CUSTODIAN", "la custodia vigente es de otra persona"));
            String cond = items.get(a.getId()).physicalCondition();
            try { after.put(a.getId(), cond == null || cond.isBlank() ? a.getPhysicalCondition() : PhysicalCondition.valueOf(cond.trim().toUpperCase())); }
            catch (IllegalArgumentException e) { failures.add(fail(a, "INVALID_CONDITION", "estado físico inválido: " + cond)); }
        }
        throwIfAny(failures);

        OperationDocument doc = support.newDocument(OperationType.DEVOLUCION, OperationStatus.CONFIRMADO, key, req.notes());
        OffsetDateTime now = OffsetDateTime.now();
        for (Asset a : assets) {
            CustodyAssignment c = open.get(a.getId());
            PhysicalCondition cond = after.get(a.getId());
            c.setStatus(CustodyStatus.CERRADA); c.setClosedAt(now); c.setClosedReason(ClosedReason.DEVUELTA);
            c.setClosingDocumentId(doc.getId()); c.setReceivedBy(support.userId());
            workSync.returned(c.getWorkOrderId(), a.getId());

            AssetMovement m = support.movement(doc, a, "DEVOLUCION");
            m.setEmployeeId(c.getEmployeeId()); m.setFromCustodianId(c.getEmployeeId()); m.setCustodyAssignmentId(c.getId());
            m.setWorkOrderId(c.getWorkOrderId());
            m.setFromLocationId(a.getCurrentLocationId()); m.setToLocationId(dest.getId());
            m.setConditionBefore(a.getPhysicalCondition().name()); m.setConditionAfter(cond.name());
            m.setNotes(items.get(a.getId()).notes());
            support.save(m);

            a.setCurrentLocationId(dest.getId()); a.setPhysicalCondition(cond);
            // una herramienta devuelta dañada queda fuera de servicio y abre un incidente para su evaluación
            if (cond == PhysicalCondition.DANADO) {
                a.setLifecycleStatus(LifecycleStatus.FUERA_DE_SERVICIO);
                damage.open(a.getId(), c.getEmployeeId(), c.getId(), c.getWorkOrderId(), support.userId(), "Devuelta como dañada" + (items.get(a.getId()).notes() == null ? "" : ": " + items.get(a.getId()).notes()));
            }
        }
        return result(doc);
    }

    // ----------------------------------------------- transferencia de custodia

    @Override @PreAuthorize("hasAuthority('custody:transfer:authorize')")
    public Operation transferCustody(CustodyTransfer req, String rawKey) {
        String key = support.requireKey(rawKey);
        var prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Employee to = activeEmployee(req.toEmployeeId());
        List<Asset> assets = support.lock(req.assetIds());
        prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Map<Long, CustodyAssignment> open = support.openCustodiesByAsset(req.assetIds());
        List<Failure> failures = new ArrayList<>();
        for (Asset a : assets) {
            CustodyAssignment c = open.get(a.getId());
            if (c == null) failures.add(fail(a, "ASSET_NOT_ASSIGNED", "no tiene una custodia abierta"));
            else if (c.getStatus() != CustodyStatus.ACTIVA) failures.add(fail(a, "CUSTODY_NOT_CONFIRMED", "la entrega aún no fue confirmada"));
            else if (c.getEmployeeId().equals(to.getId())) failures.add(fail(a, "SAME_CUSTODIAN", "ya está a cargo de esa persona"));
            else if (req.fromEmployeeId() != null && !req.fromEmployeeId().equals(c.getEmployeeId()))
                failures.add(fail(a, "WRONG_CUSTODIAN", "la custodia vigente es de otra persona"));
        }
        throwIfAny(failures);

        OperationDocument doc = support.newDocument(OperationType.TRANSFERENCIA_CUSTODIA, OperationStatus.CONFIRMADO, key, req.reason());
        OffsetDateTime now = OffsetDateTime.now();
        for (Asset a : assets) {
            CustodyAssignment old = open.get(a.getId());
            old.setStatus(CustodyStatus.CERRADA); old.setClosedAt(now); old.setClosedReason(ClosedReason.TRANSFERIDA);
            old.setClosingDocumentId(doc.getId()); old.setReceivedBy(support.userId());
            custodies.saveAndFlush(old);   // libera el índice único parcial antes de abrir la nueva

            CustodyAssignment c = new CustodyAssignment();
            c.setAssetId(a.getId()); c.setEmployeeId(to.getId()); c.setKind(old.getKind()); c.setWorkOrderId(old.getWorkOrderId());
            c.setNoWorkReason(old.getNoWorkReason()); c.setExpectedReturnAt(old.getExpectedReturnAt());
            c.setDeliveryDocumentId(doc.getId()); c.setDeliveredBy(support.userId());
            c.setStatus(CustodyStatus.ACTIVA); c.setAcceptedAt(now);
            c.setAcceptedMethod(req.acceptedMethod() == null ? AcceptedMethod.STOREKEEPER_ON_BEHALF : req.acceptedMethod());
            custodies.save(c);

            AssetMovement m = support.movement(doc, a, "TRANSFERENCIA_CUSTODIA");
            m.setEmployeeId(to.getId()); m.setFromCustodianId(old.getEmployeeId()); m.setToCustodianId(to.getId());
            m.setCustodyAssignmentId(c.getId()); m.setWorkOrderId(old.getWorkOrderId()); m.setReason(req.reason());
            m.setFromLocationId(a.getCurrentLocationId()); m.setToLocationId(a.getCurrentLocationId());
            support.save(m);
        }
        return result(doc);
    }

    // ---------------------------------------------------------------- traslado

    @Override @PreAuthorize("hasAuthority('custody:deliver')")
    public Operation transferLocation(LocationTransfer req, String rawKey) {
        String key = support.requireKey(rawKey);
        var prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Location dest = activeLocation(req.toLocationId());
        boolean transit = req.mode() == TransferMode.IN_TRANSIT;
        List<Asset> assets = support.lock(req.assetIds());
        prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        Map<Long, CustodyAssignment> open = support.openCustodiesByAsset(req.assetIds());
        List<Failure> failures = new ArrayList<>();
        for (Asset a : assets) {
            if (open.containsKey(a.getId())) failures.add(fail(a, "ASSET_IN_CUSTODY", "está en custodia de una persona; devuélvala primero"));
            else if (a.getLifecycleStatus() != LifecycleStatus.ACTIVO && a.getLifecycleStatus() != LifecycleStatus.FUERA_DE_SERVICIO && a.getLifecycleStatus() != LifecycleStatus.EN_MANTENIMIENTO)
                failures.add(fail(a, "ASSET_NOT_AVAILABLE", "no se puede trasladar (" + a.getLifecycleStatus() + ")"));
            else if (a.getInTransitToId() != null) failures.add(fail(a, "ASSET_IN_TRANSIT", "ya está en tránsito"));
            else if (transit && a.getLifecycleStatus() != LifecycleStatus.ACTIVO) failures.add(fail(a, "ASSET_NOT_AVAILABLE", "solo una herramienta operativa puede ir en tránsito"));
            else if (dest.getId().equals(a.getCurrentLocationId())) failures.add(fail(a, "SAME_LOCATION", "ya está en esa ubicación"));
        }
        throwIfAny(failures);

        OperationDocument doc = support.newDocument(OperationType.TRASLADO,
                transit ? OperationStatus.PENDIENTE_CONFIRMACION : OperationStatus.CONFIRMADO, key, req.notes());
        for (Asset a : assets) {
            AssetMovement m = support.movement(doc, a, transit ? "TRASLADO_SALIDA" : "TRASLADO_RECEPCION");
            m.setFromLocationId(a.getCurrentLocationId()); m.setToLocationId(dest.getId()); m.setNotes(req.notes());
            support.save(m);
            if (transit) a.setInTransitToId(dest.getId()); else a.setCurrentLocationId(dest.getId());
        }
        return result(doc);
    }

    @Override @PreAuthorize("hasAuthority('custody:receive')")
    public Operation receive(Long documentId) {
        OperationDocument doc = documents.findById(documentId).orElseThrow(() -> new NotFoundException("Comprobante no encontrado"));
        if (doc.getType() != OperationType.TRASLADO || doc.getStatus() != OperationStatus.PENDIENTE_CONFIRMACION)
            throw new BusinessException("NOT_IN_TRANSIT", "El traslado no está pendiente de recepción");
        List<AssetMovement> out = movements.findByDocumentIdOrderByIdAsc(documentId);
        List<Asset> assets = support.lock(out.stream().map(AssetMovement::getAssetId).toList());
        Map<Long, AssetMovement> byAsset = new HashMap<>();
        out.forEach(m -> byAsset.put(m.getAssetId(), m));
        List<Failure> failures = new ArrayList<>();
        for (Asset a : assets) if (a.getInTransitToId() == null) failures.add(fail(a, "NOT_IN_TRANSIT", "ya no está en tránsito"));
        throwIfAny(failures);
        for (Asset a : assets) {
            AssetMovement sent = byAsset.get(a.getId());
            AssetMovement m = support.movement(doc, a, "TRASLADO_RECEPCION");
            m.setFromLocationId(sent.getFromLocationId()); m.setToLocationId(a.getInTransitToId());
            support.save(m);
            a.setCurrentLocationId(a.getInTransitToId()); a.setInTransitToId(null);
        }
        doc.setStatus(OperationStatus.CONFIRMADO);
        return result(doc);
    }

    // -------------------------------------------------------------- reversión

    @Override @PreAuthorize("hasAuthority('movement:reverse')")
    public Operation reverse(Long documentId, Reverse req, String rawKey) {
        String key = support.requireKey(rawKey);
        var prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());

        OperationDocument target = documents.findById(documentId).orElseThrow(() -> new NotFoundException("Comprobante no encontrado"));
        if (target.getStatus() == OperationStatus.ANULADO || target.getType() == OperationType.AJUSTE)
            throw new BusinessException("REVERSAL_NOT_ALLOWED", "Este comprobante no se puede revertir");
        List<AssetMovement> original = movements.findByDocumentIdOrderByIdAsc(documentId);
        List<Asset> assets = support.lock(original.stream().map(AssetMovement::getAssetId).distinct().toList());
        prior = support.replay(key);
        if (prior.isPresent()) return replayed(prior.get());
        Map<Long, Asset> byId = new HashMap<>();
        assets.forEach(a -> byId.put(a.getId(), a));

        // solo se revierte si nada más ocurrió después sobre esas herramientas (si no, se corrige con una operación nueva)
        Map<Long, Long> latestOfDoc = new HashMap<>();
        original.forEach(m -> latestOfDoc.put(m.getAssetId(), m.getId()));
        List<Failure> failures = new ArrayList<>();
        for (Asset a : assets) {
            if (!latestOfDoc.get(a.getId()).equals(movements.lastMovementId(a.getId())))
                failures.add(fail(a, "NEWER_MOVEMENTS", "tuvo movimientos posteriores; corrija con una operación nueva"));
        }
        for (AssetMovement m : original)
            if (movements.existsByReversesMovementId(m.getId())) failures.add(new Failure(m.getAssetId(), byId.get(m.getAssetId()).getCode(), "ALREADY_REVERSED", "ya fue revertido"));
        throwIfAny(failures);

        OperationDocument doc = support.newDocument(OperationType.AJUSTE, OperationStatus.CONFIRMADO, key, "Reversión de " + target.getNumber() + ": " + req.reason());
        List<AssetMovement> reversed = new ArrayList<>(original);
        Collections.reverse(reversed);
        for (AssetMovement m : reversed) {
            Asset a = byId.get(m.getAssetId());
            switch (m.getType()) {
                case "ENTREGA" -> {
                    custodies.findById(m.getCustodyAssignmentId()).ifPresent(c -> c.setStatus(CustodyStatus.RECHAZADA));
                    workSync.deliveryReverted(m.getWorkOrderId(), a.getId());
                }
                case "DEVOLUCION" -> {
                    custodies.findById(m.getCustodyAssignmentId()).ifPresent(this::reopen);
                    workSync.returnReverted(m.getWorkOrderId(), a.getId());
                    damage.voidFor(a.getId(), m.getCustodyAssignmentId(), support.userId());
                    if (m.getConditionBefore() != null) a.setPhysicalCondition(PhysicalCondition.valueOf(m.getConditionBefore()));
                    if (a.getLifecycleStatus() == LifecycleStatus.FUERA_DE_SERVICIO && !"DANADO".equals(m.getConditionBefore())) a.setLifecycleStatus(LifecycleStatus.ACTIVO);
                }
                case "TRANSFERENCIA_CUSTODIA" -> {
                    custodies.findById(m.getCustodyAssignmentId()).ifPresent(c -> { c.setStatus(CustodyStatus.RECHAZADA); custodies.saveAndFlush(c); });
                    custodies.findByClosingDocumentId(documentId).stream().filter(c -> c.getAssetId().equals(a.getId())).forEach(this::reopen);
                }
                case "TRASLADO_SALIDA" -> a.setInTransitToId(null);
                case "TRASLADO_RECEPCION" -> a.setInTransitToId(null);
                default -> throw new BusinessException("REVERSAL_NOT_ALLOWED", "No se puede revertir un movimiento de tipo " + m.getType());
            }
            if (!m.getType().equals("TRASLADO_SALIDA") && !m.getType().equals("TRANSFERENCIA_CUSTODIA")) a.setCurrentLocationId(m.getFromLocationId());

            AssetMovement r = support.movement(doc, a, "REVERSION");
            r.setReversesMovementId(m.getId()); r.setEmployeeId(m.getEmployeeId());
            r.setFromLocationId(m.getToLocationId()); r.setToLocationId(m.getFromLocationId());
            r.setFromCustodianId(m.getToCustodianId()); r.setToCustodianId(m.getFromCustodianId());
            r.setReason(req.reason());
            support.save(r);
        }
        target.setStatus(OperationStatus.ANULADO);
        return result(doc);
    }

    private void reopen(CustodyAssignment c) {
        c.setStatus(CustodyStatus.ACTIVA); c.setClosedAt(null); c.setClosedReason(null); c.setClosingDocumentId(null); c.setReceivedBy(null);
        custodies.saveAndFlush(c);
    }

    // ------------------------------------------------------------------ util

    private Employee activeEmployee(Long id) {
        Employee e = employees.findById(id).orElseThrow(() -> new NotFoundException("Trabajador " + id + " no encontrado"));
        if (e.getStatus() != EmployeeStatus.ACTIVE) throw new BusinessException("EMPLOYEE_INACTIVE", "El trabajador " + e.getFullName() + " está inactivo");
        return e;
    }

    private Location activeLocation(Long id) {
        Location l = locations.findById(id).orElseThrow(() -> new NotFoundException("Ubicación " + id + " no encontrada"));
        if (!l.isActive()) throw new BusinessException("LOCATION_INACTIVE", "La ubicación " + l.getName() + " está inactiva");
        return l;
    }

    private Operation result(OperationDocument doc) {
        movements.flush();
        return queries.find(doc.getId()).orElseThrow();
    }

    private Operation replayed(OperationDocument doc) { return queries.find(doc.getId()).orElseThrow().withReplayed(true); }
}
