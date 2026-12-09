package com.carped.inventory.quality.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** kind: PREVENTIVO | CORRECTIVO. status: ABIERTA | FINALIZADA | CANCELADA. */
@Entity @Table(name = "maintenance_order") @Getter @Setter
public class MaintenanceOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(name = "incident_id") private Long incidentId;
    @Column(nullable = false) private String kind;
    @Column(nullable = false) private String status = "ABIERTA";
    @Column(nullable = false) private String description;
    private String vendor;
    @Column(name = "prior_lifecycle", nullable = false) private String priorLifecycle;
    @Column(name = "started_by", nullable = false) private Long startedBy;
    @Generated(event = EventType.INSERT) @Column(name = "started_at", insertable = false, updatable = false) private OffsetDateTime startedAt;
    @Column(name = "finished_by") private Long finishedBy;
    @Column(name = "finished_at") private OffsetDateTime finishedAt;
    private BigDecimal cost;
    @Column(name = "result_condition") private String resultCondition;
    private String notes;
}
