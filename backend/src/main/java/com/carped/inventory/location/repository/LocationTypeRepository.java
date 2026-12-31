package com.carped.inventory.location.repository;

import com.carped.inventory.location.model.LocationType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LocationTypeRepository extends JpaRepository<LocationType, Long> {
    java.util.Optional<LocationType> findByCode(String code);
    List<LocationType> findByActiveTrueOrderByName();
    boolean existsByCode(String code);
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
    List<LocationType> findAllByOrderByName();
}
