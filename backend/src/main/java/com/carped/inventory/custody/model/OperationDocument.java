package com.carped.inventory.custody.model;

import com.carped.inventory.custody.model.Enums.*;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Comprobante: una operación con varias herramientas = 1 documento + N custodias + N movimientos, en una transacción. */
@Entity @Table(name = "operation_document") @Getter @Setter
public class OperationDocument {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private OperationType type;
    @Column(nullable = false, unique = true) private String number;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private OperationStatus status = OperationStatus.CONFIRMADO;
    @Column(name = "idempotency_key") private String idempotencyKey;
    @Column(name = "created_by", nullable = false, updatable = false) private Long createdBy;
    private String notes;
}
