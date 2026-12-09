package com.carped.inventory.quality.repository;

import com.carped.inventory.quality.model.MaintenanceOrder;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MaintenanceOrderRepository extends JpaRepository<MaintenanceOrder, Long> {
    boolean existsByAssetIdAndStatus(Long assetId, String status);
}
