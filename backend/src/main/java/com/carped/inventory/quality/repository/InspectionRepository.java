package com.carped.inventory.quality.repository;

import com.carped.inventory.quality.model.Inspection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionRepository extends JpaRepository<Inspection, Long> {}
