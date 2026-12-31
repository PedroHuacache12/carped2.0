package com.carped.inventory.asset.repository;

import com.carped.inventory.asset.model.Asset;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AssetRepository extends JpaRepository<Asset, Long> {
    Optional<Asset> findByPublicId(UUID publicId);

    /** Bloqueo pesimista en orden ascendente de id: dos operaciones simultáneas sobre los mismos activos se serializan sin interbloqueo. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Asset a where a.id in :ids order by a.id")
    List<Asset> lockAllOrdered(@Param("ids") Collection<Long> ids);

    String FILTERS = """
        from asset a
        where (cast(:q as text) is null
               or lower(a.code) like lower(concat('%', cast(:q as text), '%'))
               or lower(a.name) like lower(concat('%', cast(:q as text), '%'))
               or lower(coalesce(a.serial_number, '')) like lower(concat('%', cast(:q as text), '%'))
               or lower(coalesce(a.brand, '')) like lower(concat('%', cast(:q as text), '%'))
               or lower(coalesce(a.model, '')) like lower(concat('%', cast(:q as text), '%')))
          and (cast(:categoryId as bigint) is null or a.category_id = cast(:categoryId as bigint)
               or a.category_id in (with recursive sub as (select id from asset_category where id = cast(:categoryId as bigint)
                                                           union all select c.id from asset_category c join sub on c.parent_id = sub.id)
                                    select id from sub))
          and (cast(:locationPath as text) is null
               or a.current_location_id in (select id from location where path like concat(cast(:locationPath as text), '%')))
          and (cast(:status as text) is null or a.status = cast(:status as text))
          and (cast(:status as text) is not null or a.status <> 'BAJA')""";

    @Query(value = "select a.* " + FILTERS + " order by a.code", countQuery = "select count(*) " + FILTERS, nativeQuery = true)
    Page<Asset> search(@Param("q") String q, @Param("categoryId") Long categoryId, @Param("locationPath") String locationPath,
                       @Param("status") String status, Pageable pageable);
}
