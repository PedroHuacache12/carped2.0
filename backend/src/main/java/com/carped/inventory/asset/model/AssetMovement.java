package com.carped.inventory.asset.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Immutable;
import org.hibernate.generator.EventType;

import java.time.OffsetDateTime;

/** Historial: solo inserción (Hibernate @Immutable + triggers en la BD). La hora la pone el servidor. */
@Entity @Table(name = "asset_movement") @Immutable @Getter @Setter
public class AssetMovement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(nullable = false) private String type;
    @Generated(event = EventType.INSERT) @Column(name = "occurred_at", insertable = false, updatable = false) private OffsetDateTime occurredAt;
    @Column(name = "performed_by", nullable = false) private Long performedBy;
    @Column(name = "from_location_id") private Long fromLocationId;
    @Column(name = "to_location_id") private Long toLocationId;
    @Column(name = "status_before") private String statusBefore;
    @Column(name = "status_after") private String statusAfter;
    private String notes;
}
