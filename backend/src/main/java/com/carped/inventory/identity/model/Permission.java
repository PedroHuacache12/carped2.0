package com.carped.inventory.identity.model;

import jakarta.persistence.*;
import lombok.Getter;

@Entity @Getter
public class Permission {
    @Id private Long id;
    @Column(nullable = false, unique = true) private String code;
    private String description;
}
