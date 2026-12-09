package com.carped.inventario.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity @Getter @Setter
public class Movimiento {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Herramienta herramienta;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Persona persona;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Ubicacion ubicacion;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private TipoMovimiento tipo;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private Condicion condicion;
    private String nota;
    @Column(name = "fecha_hora", nullable = false)
    private LocalDateTime fechaHora;
    @Column(name = "registrado_por", nullable = false)
    private String registradoPor;
}
