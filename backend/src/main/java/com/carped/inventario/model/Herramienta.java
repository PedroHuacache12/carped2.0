package com.carped.inventario.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
public class Herramienta {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private String codigo;
    @Column(nullable = false)
    private String nombre;
    private String marca;
    private String serie;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private EstadoHerramienta estado = EstadoHerramienta.DISPONIBLE;
    private boolean activo = true;
    /** Bloqueo optimista: evita dos movimientos simultáneos sobre la misma herramienta. */
    @Version
    private long version;
}
