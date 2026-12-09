package com.carped.inventory.project.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

/** Solicitud de herramienta para un trabajo. Lo "requerido" vive aquí; lo "asignado" vive en custody_assignment. */
@Entity @Table(name = "work_order_asset") @Getter @Setter
public class WorkOrderAsset {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "work_order_id", nullable = false) private Long workOrderId;
    @Column(name = "asset_id") private Long assetId;
    @Column(name = "category_id") private Long categoryId;
    @Column(nullable = false) private int quantity = 1;
    /** SOLICITADO, APROBADO, ENTREGADO, DEVUELTO, RECHAZADO, CANCELADO */
    @Column(nullable = false) private String status = "SOLICITADO";
    @Column(name = "requested_by") private Long requestedBy;
    @Column(name = "approved_by") private Long approvedBy;
}
