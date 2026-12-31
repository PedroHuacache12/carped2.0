package com.carped.inventory.asset.repository;

import com.carped.inventory.asset.model.AssetMovement;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssetMovementRepository extends JpaRepository<AssetMovement, Long> {}
