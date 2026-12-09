package com.carped.inventory.project.repository;

import com.carped.inventory.project.model.WorkOrderAsset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface WorkOrderAssetRepository extends JpaRepository<WorkOrderAsset, Long> {
    List<WorkOrderAsset> findByWorkOrderIdAndStatusIn(Long workOrderId, List<String> statuses);

    @Query(value = """
        select count(*) from asset a where a.id = :id and a.lifecycle_status = 'ACTIVO'
          and not exists (select 1 from custody_assignment c where c.asset_id = a.id and c.status in ('PENDIENTE_CONFIRMACION','ACTIVA'))""", nativeQuery = true)
    long countAvailable(@Param("id") Long assetId);

    @Modifying
    @Query(value = "update work_order_asset set status = 'CANCELADO' where work_order_id = :id and status in ('SOLICITADO','APROBADO')", nativeQuery = true)
    int cancelPending(@Param("id") Long workOrderId);
}
