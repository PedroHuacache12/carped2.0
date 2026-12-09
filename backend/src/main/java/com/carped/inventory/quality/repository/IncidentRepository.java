package com.carped.inventory.quality.repository;

import com.carped.inventory.quality.model.Incident;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentRepository extends JpaRepository<Incident, Long> {
    boolean existsByAssetIdAndStatus(Long assetId, String status);
}
