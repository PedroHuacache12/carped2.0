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
    @Column(nullable = false) private String username;
    @Column(name = "password_hash", nullable = false) private String passwordHash;
    @Column(name = "employee_id") private Long employeeId;
    @Column(name = "first_name") private String firstName;
    @Column(name = "paternal_surname") private String paternalSurname;
    @Column(name = "maternal_surname") private String maternalSurname;
    private String sex;
    @Column(name = "document_type") private String documentType;
    @Column(name = "document_number") private String documentNumber;
    private String phone;
    private String address;
    private boolean active = true;
    /** Permisos sueltos que se suman a los de sus roles. */
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_permission", joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> extraPermissions = new HashSet<>();

    /** Permisos que dan sus roles pero que se le quitan a esta persona. */
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_permission_denied", joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> deniedPermissions = new HashSet<>();

    /** Contraseña temporal: hasta cambiarla, la API solo deja usar /auth/me, /auth/change-password y /auth/logout. */
    @Column(name = "must_change_password") private boolean mustChangePassword;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_role", joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id"))
    private Set<Role> roles = new HashSet<>();

    /** "Nombres Paterno Materno"; si no se cargaron, el correo. */
    public String fullName() {
        String n = String.join(" ", java.util.stream.Stream.of(firstName, paternalSurname, maternalSurname)
                .filter(s -> s != null && !s.isBlank()).toList());
        return n.isBlank() ? username : n;
    }

    /** Permisos efectivos = unión de los permisos de todos sus roles. */
    public Set<String> permissionCodes() {
        Set<String> out = new HashSet<>();
        roles.forEach(r -> r.getPermissions().forEach(p -> out.add(p.getCode())));
        extraPermissions.forEach(p -> out.add(p.getCode()));
        deniedPermissions.forEach(p -> out.remove(p.getCode()));
        return out;
    }
}
