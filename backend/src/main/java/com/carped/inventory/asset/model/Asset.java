package com.carped.inventory.asset.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Entity @Getter @Setter
public class Asset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    /** Lo que codifica el QR. Lo genera la BD. */
    @Generated(event = EventType.INSERT) @Column(name = "public_id", insertable = false, updatable = false) private UUID publicId;
    @Generated(event = EventType.INSERT) @Column(insertable = false, updatable = false) private String code;
    @Column(nullable = false) private String name;
    private String description;
    @Column(name = "category_id", nullable = false) private Long categoryId;
    private String brand;
    private String model;
    @Column(name = "serial_number") private String serialNumber;
    @Column(name = "acquired_on") private LocalDate acquiredOn;
    private String supplier;
    @Column(name = "acquisition_cost") private BigDecimal acquisitionCost;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private AssetStatus status = AssetStatus.DISPONIBLE;
    /** Solo cambia con un movimiento registrado (ver AssetService.move). */
    @Column(name = "current_location_id") private Long currentLocationId;
    private String notes;
    @Column(name = "created_by", updatable = false) private Long createdBy;
    @Version private long version;
}
