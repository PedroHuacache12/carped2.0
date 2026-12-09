package com.carped.inventory.quality.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.time.OffsetDateTime;

/** Daño o pérdida. type: DANO | PERDIDA. status: ABIERTO | CERRADO. */
@Entity @Getter @Setter
public class Incident {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(nullable = false) private String type;
    @Column(nullable = false) private String status = "ABIERTO";
    @Column(nullable = false) private String description;
    @Column(name = "reported_by", nullable = false) private Long reportedBy;
    @Generated(event = EventType.INSERT) @Column(name = "reported_at", insertable = false, updatable = false) private OffsetDateTime reportedAt;
    @Column(name = "employee_id") private Long employeeId;
    @Column(name = "custody_assignment_id") private Long custodyAssignmentId;
    @Column(name = "work_order_id") private Long workOrderId;
    private String decision;
    private String resolution;
    @Column(name = "resolved_by") private Long resolvedBy;
    @Column(name = "resolved_at") private OffsetDateTime resolvedAt;
    @Column(name = "inspection_id") private Long inspectionId;
}
