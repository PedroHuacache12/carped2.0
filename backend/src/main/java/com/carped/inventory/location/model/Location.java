package com.carped.inventory.location.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
public class Location {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "parent_id") private Long parentId;
    @Column(name = "type_id", nullable = false) private Long typeId;
    private String code;
    @Column(nullable = false) private String name;
    /** Ruta materializada '/1/4/9/': permite consultar subárboles con LIKE indexado. */
    @Column(nullable = false) private String path = "/";
    @Column(nullable = false) private int depth;
    @Column(name = "project_id") private Long projectId;
    private boolean active = true;
    @Version private long version;
}
