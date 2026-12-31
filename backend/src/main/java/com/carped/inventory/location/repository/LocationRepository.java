package com.carped.inventory.location.repository;

import com.carped.inventory.location.model.Location;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface LocationRepository extends JpaRepository<Location, Long> {
    List<Location> findByActiveTrueOrderByPath();
    List<Location> findByParentIdAndActiveTrue(Long parentId);
    Optional<Location> findByPublicId(java.util.UUID publicId);
    Optional<Location> findByCodeIgnoreCase(String code);
    boolean existsByCodeIgnoreCaseAndIdNot(String code, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Location l where l.id = :id")
    Optional<Location> lockById(@Param("id") Long id);

    long countByTypeIdAndActiveTrue(Long typeId);

    interface AssetCount { Long getLocationId(); long getTotal(); }

    @Query(value = "select current_location_id as locationId, count(*) as total from asset where current_location_id is not null group by current_location_id", nativeQuery = true)
    List<AssetCount> countAssetsPerLocation();

    @Query(value = "select count(*) from asset a join location l on l.id = a.current_location_id where l.path like concat(cast(:prefix as text), '%')", nativeQuery = true)
    long countAssetsInSubtree(@Param("prefix") String prefix);

    @Query("select count(l) from Location l where l.active = true and l.path like concat(:prefix, '%') and l.id <> :id")
    long countActiveDescendants(@Param("prefix") String prefix, @Param("id") Long id);

    /** Reescribe ruta y profundidad de todo el subárbol al mover un nodo (misma transacción). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        update location set path = cast(:newPrefix as text) || substring(path, length(cast(:oldPrefix as text)) + 1),
                            depth = depth + :delta, version = version + 1
        where path like concat(cast(:oldPrefix as text), '%')""", nativeQuery = true)
    int rewriteSubtree(@Param("oldPrefix") String oldPrefix, @Param("newPrefix") String newPrefix, @Param("delta") int delta);
}
