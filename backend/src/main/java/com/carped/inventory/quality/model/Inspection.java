package com.carped.inventory.quality.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.time.OffsetDateTime;

@Entity @Getter @Setter
public class Inspection {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(name = "incident_id") private Long incidentId;
    @Column(name = "inspected_by", nullable = false) private Long inspectedBy;
    @Generated(event = EventType.INSERT) @Column(name = "inspected_at", insertable = false, updatable = false) private OffsetDateTime inspectedAt;
    /** APTO | REQUIERE_MANTENIMIENTO | NO_APTO */
    @Column(nullable = false) private String result;
    @Column(name = "condition_found", nullable = false) private String conditionFound;
    private String notes;
}
