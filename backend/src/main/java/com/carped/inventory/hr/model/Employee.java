package com.carped.inventory.hr.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.time.LocalDate;

@Entity @Getter @Setter
public class Employee {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Generated(event = EventType.INSERT) @Column(insertable = false, updatable = false) private String code;   // lo asigna la BD
    @Column(name = "full_name", nullable = false) private String fullName;
    @Column(name = "document_type") private String documentType;
    @Column(name = "document_number") private String documentNumber;
    @Column(name = "job_title") private String jobTitle;
    private String area;
    private String phone;
    @Column(name = "first_name") private String firstName;
    @Column(name = "paternal_surname") private String paternalSurname;
    @Column(name = "maternal_surname") private String maternalSurname;
    private String sex;
    private String email;
    private String address;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private EmployeeStatus status = EmployeeStatus.ACTIVE;
    @Column(name = "hired_on") private LocalDate hiredOn;
    @Column(name = "left_on") private LocalDate leftOn;
    private String notes;
    @Version private long version;
}
