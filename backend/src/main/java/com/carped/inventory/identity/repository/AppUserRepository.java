package com.carped.inventory.identity.repository;

import com.carped.inventory.identity.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailAndActiveTrue(String email);
    boolean existsByEmail(String email);
    boolean existsByDocumentTypeAndDocumentNumberAndIdNot(String documentType, String documentNumber, Long id);
}
