package com.carped.inventory.quality.service.impl;

import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.model.AssetMovement;
import com.carped.inventory.asset.repository.AssetMovementRepository;
import com.carped.inventory.asset.repository.AssetRepository;
import com.carped.inventory.common.exception.NotFoundException;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.custody.model.CustodyAssignment;
import com.carped.inventory.custody.model.Enums.CustodyStatus;
import com.carped.inventory.custody.repository.CustodyAssignmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Optional;

/** Piezas comunes de calidad: bloquear la herramienta y escribir en el libro mayor. */
@Component @RequiredArgsConstructor
class LedgerWriter {
    private final AssetRepository assets;
    private final AssetMovementRepository movements;
    private final CustodyAssignmentRepository custodies;
    final CurrentUser user;

    Asset lock(Long assetId) {
        List<Asset> found = assets.lockAllOrdered(List.of(assetId));
        if (found.isEmpty()) throw new NotFoundException("Herramienta no encontrada: " + assetId);
        return found.get(0);
    }

    Optional<CustodyAssignment> openCustody(Long assetId) {
        return custodies.findByAssetIdInAndStatusIn(List.of(assetId), List.of(CustodyStatus.PENDIENTE_CONFIRMACION, CustodyStatus.ACTIVA)).stream().findFirst();
    }

    /** Asiento con la ubicación y condición actuales; el llamador ajusta lo que cambia y lo guarda con save(). */
    AssetMovement draft(Asset a, String type, String reason) {
        AssetMovement m = new AssetMovement();
        m.setAssetId(a.getId()); m.setType(type); m.setPerformedBy(user.id()); m.setReason(reason);
        m.setFromLocationId(a.getCurrentLocationId()); m.setToLocationId(a.getCurrentLocationId());
        m.setConditionBefore(a.getPhysicalCondition().name()); m.setConditionAfter(a.getPhysicalCondition().name());
        return m;
    }

    void save(AssetMovement m) { movements.save(m); }
}
