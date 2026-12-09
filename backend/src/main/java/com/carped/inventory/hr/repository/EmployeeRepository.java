package com.carped.inventory.hr.repository;

import com.carped.inventory.hr.model.Employee;
import com.carped.inventory.hr.model.EmployeeStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    @Query("""
        select e from Employee e
        where (:status is null or e.status = :status)
          and (:q is null or lower(e.fullName) like lower(concat('%', cast(:q as string), '%'))
                          or lower(e.code) like lower(concat('%', cast(:q as string), '%'))
                          or e.documentNumber like concat('%', cast(:q as string), '%'))
        order by e.fullName
        """)
    Page<Employee> search(@Param("status") EmployeeStatus status, @Param("q") String q, Pageable pageable);

    @Query(value = "select count(*) from custody_assignment where employee_id = :id and status in ('PENDIENTE_CONFIRMACION','ACTIVA')", nativeQuery = true)
    long countOpenCustodies(@Param("id") Long id);
}
