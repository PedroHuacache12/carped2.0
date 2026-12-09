package com.carped.inventory.project.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.time.LocalDate;

@Entity @Getter @Setter
public class Project {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Generated(event = EventType.INSERT) @Column(insertable = false, updatable = false) private String code;
    @Column(nullable = false) private String name;
    private String client;
    private String address;
    @Column(name = "manager_id") private Long managerId;
    @Column(name = "starts_on") private LocalDate startsOn;
    @Column(name = "ends_on") private LocalDate endsOn;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private WorkStatus status = WorkStatus.PLANNED;
    private String notes;
    @Version private long version;
}
