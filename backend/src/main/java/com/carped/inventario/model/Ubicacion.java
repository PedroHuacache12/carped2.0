package com.carped.inventario.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity @Getter @Setter
public class Ubicacion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String nombre;
    @Enumerated(EnumType.STRING) @Column(nullable = false)
    private TipoUbicacion tipo;
    private String direccion;
    private boolean activo = true;
}
