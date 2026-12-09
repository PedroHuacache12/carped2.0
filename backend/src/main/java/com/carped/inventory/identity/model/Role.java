package com.carped.inventory.identity.model;

import jakarta.persistence.*;
import lombok.Getter;
import java.util.HashSet;
import java.util.Set;

@Entity @Getter
public class Role {
    @Id private Long id;
    @Column(nullable = false, unique = true) private String code;
    @Column(nullable = false) private String name;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "role_permission", joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();
}
