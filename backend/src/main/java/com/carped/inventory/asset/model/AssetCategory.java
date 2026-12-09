package com.carped.inventory.asset.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Table(name = "asset_category") @Getter @Setter
public class AssetCategory {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "parent_id") private Long parentId;
    @Column(nullable = false) private String name;
    /** Solo INDIVIDUAL por ahora; los consumibles quedan fuera de alcance (D-6). */
    @Column(name = "tracking_mode", nullable = false) private String trackingMode = "INDIVIDUAL";
    private boolean active = true;
}
