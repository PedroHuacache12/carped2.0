package com.carped.inventory.project.repository;

import com.carped.inventory.project.model.Project;
import com.carped.inventory.project.model.WorkStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProjectRepository extends JpaRepository<Project, Long> {
    @Query("""
        select p from Project p
        where (:status is null or p.status = :status)
          and (:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%'))
                          or lower(p.code) like lower(concat('%', cast(:q as string), '%'))
                          or lower(p.client) like lower(concat('%', cast(:q as string), '%')))
        order by p.id desc
        """)
    Page<Project> search(@Param("status") WorkStatus status, @Param("q") String q, Pageable pageable);
}
