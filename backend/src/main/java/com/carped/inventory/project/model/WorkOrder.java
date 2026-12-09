package com.carped.inventory.project.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.time.LocalDate;
import java.time.OffsetDateTime;

@Entity @Table(name = "work_order") @Getter @Setter
public class WorkOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Generated(event = EventType.INSERT) @Column(insertable = false, updatable = false) private String code;
    @Column(name = "project_id", nullable = false) private Long projectId;
    @Column(nullable = false) private String name;
    private String description;
    @Column(name = "scheduled_for") private LocalDate scheduledFor;
    @Column(name = "started_at") private OffsetDateTime startedAt;
    @Column(name = "finished_at") private OffsetDateTime finishedAt;
    @Column(name = "lead_id") private Long leadId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private WorkStatus status = WorkStatus.PLANNED;
    private String notes;
    @Version private long version;
}
