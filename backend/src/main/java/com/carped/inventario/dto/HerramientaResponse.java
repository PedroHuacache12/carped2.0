package com.carped.inventario.dto;

import com.carped.inventario.model.EstadoHerramienta;

/** personaActual y ubicacionActual solo vienen cuando la herramienta está EN_USO. */
public record HerramientaResponse(Long id, String codigo, String nombre, String marca, String serie,
                                  EstadoHerramienta estado, String personaActual, String ubicacionActual) {}
