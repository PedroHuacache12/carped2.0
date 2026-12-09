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

    /** Estado operativo calculado (no se almacena): ciclo de vida, o ASIGNADO si hay custodia abierta, o DISPONIBLE. */
    String OPERATIONAL = """
        (case when a.lifecycle_status <> 'ACTIVO' then a.lifecycle_status
              when exists (select 1 from custody_assignment c where c.asset_id = a.id and c.status in ('PENDIENTE_CONFIRMACION','ACTIVA')) then 'ASIGNADO'
              else 'DISPONIBLE' end)""";

    String FILTERS = """
        from asset a
        where (cast(:q as text) is null
               or lower(a.code) like lower(concat('%', cast(:q as text), '%'))
               or lower(a.name) like lower(concat('%', cast(:q as text), '%'))
               or lower(coalesce(a.serial_number, '')) like lower(concat('%', cast(:q as text), '%'))
               or lower(coalesce(a.brand, '')) like lower(concat('%', cast(:q as text), '%')))
          and (cast(:categoryId as bigint) is null or a.category_id = cast(:categoryId as bigint)
               or a.category_id in (with recursive sub as (select id from asset_category where id = cast(:categoryId as bigint)
                                                           union all select c.id from asset_category c join sub on c.parent_id = sub.id)
                                    select id from sub))
          and (cast(:locationPath as text) is null
               or a.current_location_id in (select id from location where path like concat(cast(:locationPath as text), '%')))
          and (cast(:status as text) is null or """ + OPERATIONAL + " = cast(:status as text))";

    @Query(value = "select a.* " + FILTERS + " order by a.code", countQuery = "select count(*) " + FILTERS, nativeQuery = true)
    Page<Asset> search(@Param("q") String q, @Param("categoryId") Long categoryId, @Param("locationPath") String locationPath,
                       @Param("status") String status, Pageable pageable);

    interface OpenCustody { Long getAssetId(); Long getEmployeeId(); String getEmployeeName(); String getKind(); String getStatus(); }

    @Query(value = """
        select c.asset_id as assetId, c.employee_id as employeeId, e.full_name as employeeName, c.kind as kind, c.status as status
        from custody_assignment c join employee e on e.id = c.employee_id
        where c.asset_id in (:ids) and c.status in ('PENDIENTE_CONFIRMACION','ACTIVA')""", nativeQuery = true)
    List<OpenCustody> openCustodies(@Param("ids") Collection<Long> ids);
}
