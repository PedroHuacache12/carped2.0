package com.carped.inventory.custody.service.impl;

import com.carped.inventory.asset.model.Asset;
import com.carped.inventory.asset.model.AssetMovement;
import com.carped.inventory.asset.repository.AssetMovementRepository;
import com.carped.inventory.asset.repository.AssetRepository;
import com.carped.inventory.common.exception.BusinessException;
import com.carped.inventory.common.exception.OperationRejectedException;
import com.carped.inventory.common.exception.OperationRejectedException.Failure;
import com.carped.inventory.common.security.CurrentUser;
import com.carped.inventory.custody.model.CustodyAssignment;
import com.carped.inventory.custody.model.Enums.*;
import com.carped.inventory.custody.model.OperationDocument;
import com.carped.inventory.custody.repository.CustodyAssignmentRepository;
import com.carped.inventory.custody.repository.OperationDocumentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Piezas comunes de todas las operaciones: bloqueo ordenado, idempotencia, comprobantes y asientos del libro mayor. */
@Component @RequiredArgsConstructor
class OperationSupport {
    static final List<CustodyStatus> OPEN = List.of(CustodyStatus.PENDIENTE_CONFIRMACION, CustodyStatus.ACTIVA);

    private final AssetRepository assets;
    private final OperationDocumentRepository documents;
    private final AssetMovementRepository movements;
    private final CustodyAssignmentRepository custodies;
    private final CurrentUser user;

    String requireKey(String key) {
        if (key == null || key.isBlank() || key.length() > 80)
            throw new BusinessException("IDEMPOTENCY_KEY_INVALID", "Falta una clave de idempotencia válida (cabecera Idempotency-Key, hasta 80 caracteres)");
        return key.trim();
    }

    /** Un reintento (o doble clic) con la misma clave devuelve el resultado original en vez de duplicar. */
    Optional<OperationDocument> replay(String key) { return documents.findByCreatedByAndIdempotencyKey(user.id(), key); }

    /** Bloquea los activos con FOR UPDATE en orden ascendente de id. Falla si falta alguno o hay ids repetidos. */
    List<Asset> lock(List<Long> ids) {
        if (new HashSet<>(ids).size() != ids.size()) throw new BusinessException("DUPLICATE_ASSET", "Hay herramientas repetidas en la operación");
        List<Asset> found = assets.lockAllOrdered(ids);
        if (found.size() != ids.size()) {
            Set<Long> have = found.stream().map(Asset::getId).collect(Collectors.toSet());
            throw new OperationRejectedException(ids.stream().filter(i -> !have.contains(i))
                    .map(i -> new Failure(i, null, "ASSET_NOT_FOUND", "La herramienta " + i + " no existe")).toList());
        }
        return found;
    }

    Map<Long, CustodyAssignment> openCustodiesByAsset(Collection<Long> assetIds) {
        return custodies.findByAssetIdInAndStatusIn(assetIds, OPEN).stream().collect(Collectors.toMap(CustodyAssignment::getAssetId, c -> c));
    }

    OperationDocument newDocument(OperationType type, OperationStatus status, String key, String notes) {
        OperationDocument d = new OperationDocument();
        d.setType(type); d.setStatus(status); d.setIdempotencyKey(key); d.setNotes(notes); d.setCreatedBy(user.id());
        d.setNumber("%s-%d-%06d".formatted(prefix(type), LocalDate.now().getYear(), documents.nextNumber()));
        return documents.saveAndFlush(d);
    }

    AssetMovement movement(OperationDocument doc, Asset asset, String type) {
        AssetMovement m = new AssetMovement();
        m.setDocumentId(doc.getId()); m.setAssetId(asset.getId()); m.setType(type); m.setPerformedBy(user.id());
        return m;
    }

    AssetMovement save(AssetMovement m) { return movements.save(m); }

    Long userId() { return user.id(); }

    static Failure fail(Asset a, String code, String message) { return new Failure(a.getId(), a.getCode(), code, a.getCode() + ": " + message); }

    static void throwIfAny(List<Failure> failures) { if (!failures.isEmpty()) throw new OperationRejectedException(failures); }

    private static String prefix(OperationType t) {
        return switch (t) { case ENTREGA -> "ENT"; case DEVOLUCION -> "DEV"; case TRANSFERENCIA_CUSTODIA -> "TRC"; case TRASLADO -> "TRA"; case AJUSTE -> "AJU"; };
    }
}
