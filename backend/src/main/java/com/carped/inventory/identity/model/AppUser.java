package com.carped.inventory.identity.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.util.HashSet;
import java.util.Set;

@Entity @Table(name = "app_user") @Getter @Setter
public class AppUser {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String email;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    @Column(name = "employee_id") private Long employeeId;
    private boolean active = true;
    /** Contraseña temporal: hasta cambiarla, la API solo deja usar /auth/me, /auth/change-password y /auth/logout. */
    @Column(name = "must_change_password") private boolean mustChangePassword;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    /** Permisos efectivos = unión de los permisos de todos sus roles. */
    public Set<String> permissionCodes() {
        Set<String> out = new HashSet<>();
        roles.forEach(r -> r.getPermissions().forEach(p -> out.add(p.getCode())));
        return out;
    }
}
