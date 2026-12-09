package com.carped.inventory.asset.repository;

import com.carped.inventory.asset.model.LabelTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LabelTemplateRepository extends JpaRepository<LabelTemplate, Long> {
    List<LabelTemplate> findByActiveTrueOrderById();
}
