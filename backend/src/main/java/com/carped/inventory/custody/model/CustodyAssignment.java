package com.carped.inventory.custody.model;

import com.carped.inventory.custody.model.Enums.*;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.OffsetDateTime;

/** Quién es responsable de un activo, desde y hasta cuándo. A lo sumo UNA abierta por activo (índice único parcial en la BD). */
@Entity @Table(name = "custody_assignment") @Getter @Setter
public class CustodyAssignment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "asset_id", nullable = false) private Long assetId;
    @Column(name = "employee_id", nullable = false) private Long employeeId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private CustodyKind kind;
    @Column(name = "work_order_id") private Long workOrderId;
    @Column(name = "no_work_reason") private String noWorkReason;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private CustodyStatus status;
    @Column(name = "delivery_document_id", nullable = false) private Long deliveryDocumentId;
    @Column(name = "delivered_by", nullable = false) private Long deliveredBy;
    @Column(name = "delivered_at", nullable = false) private OffsetDateTime deliveredAt = OffsetDateTime.now();
    @Column(name = "accepted_at") private OffsetDateTime acceptedAt;
    @Enumerated(EnumType.STRING) @Column(name = "accepted_method") private AcceptedMethod acceptedMethod;
    @Column(name = "expected_return_at") private OffsetDateTime expectedReturnAt;
    @Column(name = "closed_at") private OffsetDateTime closedAt;
    @Enumerated(EnumType.STRING) @Column(name = "closed_reason") private ClosedReason closedReason;
    @Column(name = "closing_document_id") private Long closingDocumentId;
    @Column(name = "received_by") private Long receivedBy;
    @Version private long version;

    public boolean isOpen() { return status == CustodyStatus.ACTIVA || status == CustodyStatus.PENDIENTE_CONFIRMACION; }
}
