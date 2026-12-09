package com.carped.inventory.location.repository;

import com.carped.inventory.location.model.LocationType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LocationTypeRepository extends JpaRepository<LocationType, Long> {
    List<LocationType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
}
