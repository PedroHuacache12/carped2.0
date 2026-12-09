package com.carped.inventory.asset.repository;

import com.carped.inventory.asset.model.AssetMovement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface AssetMovementRepository extends JpaRepository<AssetMovement, Long> {
    List<AssetMovement> findByDocumentIdOrderByIdAsc(Long documentId);

    @Query(value = "select max(id) from asset_movement where asset_id = :assetId", nativeQuery = true)
    Long lastMovementId(@Param("assetId") Long assetId);

    boolean existsByReversesMovementId(Long movementId);
}
