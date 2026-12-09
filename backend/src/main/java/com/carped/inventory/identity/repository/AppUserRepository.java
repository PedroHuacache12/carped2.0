package com.carped.inventory.identity.repository;

import com.carped.inventory.identity.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByEmailAndActiveTrue(String email);
    boolean existsByEmail(String email);
    @org.springframework.data.jpa.repository.Query("select count(u) > 0 from AppUser u where lower(u.username) = lower(:username) and u.id <> :id")
    boolean usernameTaken(@org.springframework.data.repository.query.Param("username") String username, @org.springframework.data.repository.query.Param("id") Long id);
    /** Acceso por usuario o por correo (ambos únicos, sin distinguir mayúsculas). */
    @org.springframework.data.jpa.repository.Query("select u from AppUser u where u.active = true and (lower(u.username) = :login or lower(u.email) = :login)")
    Optional<AppUser> findActiveByLogin(@org.springframework.data.repository.query.Param("login") String login);
    boolean existsByDocumentTypeAndDocumentNumberAndIdNot(String documentType, String documentNumber, Long id);
}
