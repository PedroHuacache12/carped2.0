package com.carped.inventory.asset.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Immutable;
import org.hibernate.generator.EventType;
import java.time.OffsetDateTime;

/** Libro mayor: solo inserción (Hibernate @Immutable + triggers en la BD). La hora la pone el servidor, nunca el cliente. */
@Entity @Table(name = "asset_movement") @Immutable @Getter @Setter
public class AssetMovement {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "document_id") private Long documentId;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(nullable = false) private String type;
    @Generated(event = EventType.INSERT) @Column(name = "occurred_at", insertable = false, updatable = false) private OffsetDateTime occurredAt;
    @Column(name = "performed_by", nullable = false) private Long performedBy;
    @Column(name = "employee_id") private Long employeeId;
    @Column(name = "from_custodian_id") private Long fromCustodianId;
    @Column(name = "to_custodian_id") private Long toCustodianId;
    @Column(name = "from_location_id") private Long fromLocationId;
    @Column(name = "to_location_id") private Long toLocationId;
    @Column(name = "work_order_id") private Long workOrderId;
    @Column(name = "custody_assignment_id") private Long custodyAssignmentId;
    @Column(name = "condition_before") private String conditionBefore;
    @Column(name = "condition_after") private String conditionAfter;
    private String reason;
    private String notes;
    @Column(name = "reverses_movement_id") private Long reversesMovementId;
}
