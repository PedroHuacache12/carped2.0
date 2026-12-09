package com.carped.inventory.quality.service.impl;

import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.model.LifecycleStatus;
import com.carped.inventory.asset.model.PhysicalCondition;
import com.carped.inventory.common.audit.AuditService;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.web.PageResponse;
import com.carped.inventory.quality.dto.Requests.*;
import com.carped.inventory.quality.dto.Responses.MaintenanceResponse;
import com.carped.inventory.quality.model.MaintenanceOrder;
import com.carped.inventory.quality.repository.MaintenanceOrderRepository;
import com.carped.inventory.quality.repository.QualityQueryRepository;
import com.carped.inventory.quality.service.MaintenanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.OffsetDateTime;
import java.util.Map;

@Service @RequiredArgsConstructor @Transactional
class MaintenanceServiceImpl implements MaintenanceService {
    private final LedgerWriter ledger;
    private final MaintenanceOps ops;
    private final MaintenanceOrderRepository orders;
    private final QualityQueryRepository queries;
    private final AuditService audit;

    @Override @Transactional(readOnly = true) @PreAuthorize("hasAuthority('quality:read')")
    public PageResponse<MaintenanceResponse> list(String status, Long assetId, int page, int size) {
        var d = queries.maintenance(status, assetId, page, size);
        return new PageResponse<>(d.items(), page, size, d.total(), (int) Math.ceil(d.total() / (double) size));
    }

    @Override @PreAuthorize("hasAuthority('maintenance:write')")
    public MaintenanceResponse start(MaintenanceStart req) {
        Asset a = ledger.lock(req.assetId());
        MaintenanceOrder o = ops.open(a, req.kind(), null, req.description(), req.vendor());
        audit.other("asset", a.getId(), "OTHER", Map.of("maintenanceStarted", o.getId()));
        return queries.maintenance(o.getId());
    }

    @Override @PreAuthorize("hasAuthority('maintenance:write')")
    public MaintenanceResponse finish(Long id, MaintenanceFinish req) {
        MaintenanceOrder o = open(id);
        Asset a = ledger.lock(o.getAssetId());
        PhysicalCondition cond = req.operational() ? (req.resultCondition() == null ? PhysicalCondition.BUENO : req.resultCondition()) : PhysicalCondition.DANADO;
        if (req.operational() && cond == PhysicalCondition.DANADO) throw new BusinessException("INVALID_CONDITION", "Una herramienta operativa no puede quedar como DANADO");
        var m = ledger.draft(a, "MANTENIMIENTO_FIN", req.operational() ? "Reparada" : "No reparable");
        m.setConditionAfter(cond.name());
        ledger.save(m);
        a.setPhysicalCondition(cond);
        a.setLifecycleStatus(req.operational() ? LifecycleStatus.ACTIVO : LifecycleStatus.FUERA_DE_SERVICIO);
        o.setStatus("FINALIZADA"); o.setFinishedBy(ledger.user.id()); o.setFinishedAt(OffsetDateTime.now());
        o.setCost(req.cost()); o.setResultCondition(cond.name()); o.setNotes(req.notes());
        orders.flush();
        return queries.maintenance(id);
    }

    @Override @PreAuthorize("hasAuthority('maintenance:write')")
    public MaintenanceResponse cancel(Long id) {
        MaintenanceOrder o = open(id);
        Asset a = ledger.lock(o.getAssetId());
        ledger.save(ledger.draft(a, "MANTENIMIENTO_FIN", "Orden cancelada"));
        a.setLifecycleStatus(LifecycleStatus.valueOf(o.getPriorLifecycle()));
        o.setStatus("CANCELADA"); o.setFinishedBy(ledger.user.id()); o.setFinishedAt(OffsetDateTime.now());
        orders.flush();
        return queries.maintenance(id);
    }

    private MaintenanceOrder open(Long id) {
        MaintenanceOrder o = orders.findById(id).orElseThrow(() -> new NotFoundException("Orden de mantenimiento no encontrada: " + id));
        if (!o.getStatus().equals("ABIERTA")) throw new BusinessException("MAINTENANCE_CLOSED", "La orden ya está " + o.getStatus());
        return o;
    }
}
