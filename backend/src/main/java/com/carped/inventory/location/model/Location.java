package com.carped.inventory.location.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.util.UUID;

@Entity @Getter @Setter
public class Location {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Generated(event = EventType.INSERT) @Column(name = "public_id", insertable = false, updatable = false) private UUID publicId;
    @Column(name = "parent_id") private Long parentId;
    @Column(name = "type_id", nullable = false) private Long typeId;
    private String code;
    @Column(nullable = false) private String name;
    /** Ruta materializada '/1/4/9/': permite consultar subárboles con LIKE indexado. */
    @Column(nullable = false) private String path = "/";
    @Column(nullable = false) private int depth;
    private boolean active = true;
    @Column(name = "pos_x") private java.math.BigDecimal posX;
    @Column(name = "pos_z") private java.math.BigDecimal posZ;
    @Column(name = "rot_y") private java.math.BigDecimal rotY;
    @Version private long version;
}
