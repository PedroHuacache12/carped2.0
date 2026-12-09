package com.carped.inventory.asset.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Immutable;

/** Libro mayor: solo inserción (Hibernate @Immutable + triggers en la BD). */
@Entity @Table(name = "asset_movement") @Immutable @Getter @Setter
public class AssetMovement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "document_id") private Long documentId;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(nullable = false) private String type;
    @Column(name = "performed_by", nullable = false) private Long performedBy;
    @Column(name = "employee_id") private Long employeeId;
    @Column(name = "from_location_id") private Long fromLocationId;
    @Column(name = "to_location_id") private Long toLocationId;
    @Column(name = "condition_after") private String conditionAfter;
    private String reason;
    private String notes;
}
