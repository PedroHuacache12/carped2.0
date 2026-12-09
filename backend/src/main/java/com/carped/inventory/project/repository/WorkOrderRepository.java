package com.carped.inventory.project.repository;

import com.carped.inventory.project.model.WorkOrder;
import com.carped.inventory.project.model.WorkStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {
    @Query("""
        select w from WorkOrder w
        where (:projectId is null or w.projectId = :projectId)
          and (:status is null or w.status = :status)
          and (:q is null or lower(w.name) like lower(concat('%', cast(:q as string), '%'))
                          or lower(w.code) like lower(concat('%', cast(:q as string), '%')))
        order by w.id desc
        """)
    Page<WorkOrder> search(@Param("projectId") Long projectId, @Param("status") WorkStatus status, @Param("q") String q, Pageable pageable);

    @Query("select count(w) from WorkOrder w where w.projectId = :projectId and w.status in (com.carped.inventory.project.model.WorkStatus.PLANNED, com.carped.inventory.project.model.WorkStatus.IN_PROGRESS, com.carped.inventory.project.model.WorkStatus.SUSPENDED)")
    long countOpen(@Param("projectId") Long projectId);

    @Query(value = "select count(*) from custody_assignment where work_order_id = :id and status in ('PENDIENTE_CONFIRMACION','ACTIVA')", nativeQuery = true)
    long countOpenCustodies(@Param("id") Long id);
}
