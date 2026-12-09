package com.carped.inventory.identity.repository;

import com.carped.inventory.identity.model.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {
    Optional<Role> findByCode(String code);
    boolean existsByCode(String code);
    @Query("select count(u) from AppUser u join u.roles r where r.id = :roleId")
    long countUsers(@Param("roleId") Long roleId);
    @Query("select u.id from AppUser u join u.roles r where r.id = :roleId")
    java.util.List<Long> userIds(@Param("roleId") Long roleId);
}
