package com.carped.inventory.quality.service.impl;

import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.model.LifecycleStatus;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.quality.model.MaintenanceOrder;
import com.carped.inventory.quality.repository.IncidentRepository;
import com.carped.inventory.quality.repository.MaintenanceOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Abrir una orden de mantenimiento: lo comparten la orden directa y la decisión "mantenimiento" de un incidente. */
@Component @RequiredArgsConstructor
class MaintenanceOps {
    private final LedgerWriter ledger;
    private final MaintenanceOrderRepository orders;
    private final IncidentRepository incidents;

    MaintenanceOrder open(Asset a, String kind, Long incidentId, String description, String vendor) {
        if (a.getLifecycleStatus() != LifecycleStatus.ACTIVO && a.getLifecycleStatus() != LifecycleStatus.FUERA_DE_SERVICIO)
            throw new BusinessException("ASSET_NOT_AVAILABLE", a.getCode() + " no admite mantenimiento (" + a.getLifecycleStatus() + ")");
        if (ledger.openCustody(a.getId()).isPresent())
            throw new BusinessException("ASSET_IN_CUSTODY", a.getCode() + " está en custodia: devuélvala al almacén primero");
        if (a.getInTransitToId() != null) throw new BusinessException("ASSET_IN_TRANSIT", a.getCode() + " está en tránsito");
        if (orders.existsByAssetIdAndStatus(a.getId(), "ABIERTA")) throw new BusinessException("MAINTENANCE_OPEN", a.getCode() + " ya tiene una orden de mantenimiento abierta");
        if (incidentId == null && incidents.existsByAssetIdAndStatus(a.getId(), "ABIERTO"))
            throw new BusinessException("INCIDENT_OPEN", a.getCode() + " tiene un incidente abierto: evalúelo (puede derivar en mantenimiento)");

        MaintenanceOrder o = new MaintenanceOrder();
        o.setAssetId(a.getId()); o.setIncidentId(incidentId); o.setKind(kind); o.setDescription(description); o.setVendor(vendor);
        o.setPriorLifecycle(a.getLifecycleStatus().name()); o.setStartedBy(ledger.user.id());
        orders.saveAndFlush(o);
        ledger.save(ledger.draft(a, "MANTENIMIENTO_INICIO", description));
        a.setLifecycleStatus(LifecycleStatus.EN_MANTENIMIENTO);
        return o;
    }
}
