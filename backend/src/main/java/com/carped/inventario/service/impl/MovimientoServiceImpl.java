package com.carped.inventario.service.impl;

import com.carped.inventario.dto.*;
import com.carped.inventario.exception.BusinessException;
import com.carped.inventario.exception.NotFoundException;
import com.carped.inventario.model.*;
import com.carped.inventario.repository.*;
import com.carped.inventario.service.MovimientoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Service @RequiredArgsConstructor @Transactional
public class MovimientoServiceImpl implements MovimientoService {
    private final HerramientaRepository herramientas;
    private final PersonaRepository personas;
    private final UbicacionRepository ubicaciones;
    private final MovimientoRepository movimientos;

    public MovimientoResponse registrar(MovimientoRequest req, String usuario) {
        Herramienta h = herramientas.findByIdAndActivoTrue(req.herramientaId())
                .orElseThrow(() -> new NotFoundException("Herramienta no encontrada: " + req.herramientaId()));
        Persona p = personas.findByIdAndActivoTrue(req.personaId())
                .orElseThrow(() -> new NotFoundException("Persona no encontrada: " + req.personaId()));
        Ubicacion u = ubicaciones.findByIdAndActivoTrue(req.ubicacionId())
                .orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + req.ubicacionId()));
        Condicion condicion = req.condicion() == null ? Condicion.BUENA : req.condicion();

        if (req.tipo() == TipoMovimiento.SALIDA) {
            if (h.getEstado() != EstadoHerramienta.DISPONIBLE)
                throw new BusinessException("No se puede dar salida: la herramienta está " + h.getEstado());
            h.setEstado(EstadoHerramienta.EN_USO);
        } else {
            if (h.getEstado() != EstadoHerramienta.EN_USO)
                throw new BusinessException("No se puede devolver: la herramienta no está en uso (" + h.getEstado() + ")");
            h.setEstado(condicion == Condicion.DANADA ? EstadoHerramienta.REPARACION : EstadoHerramienta.DISPONIBLE);
        }

        Movimiento m = new Movimiento();
        m.setHerramienta(h); m.setPersona(p); m.setUbicacion(u);
        m.setTipo(req.tipo()); m.setCondicion(condicion); m.setNota(req.nota());
        m.setFechaHora(LocalDateTime.now()); m.setRegistradoPor(usuario);
        return aDto(movimientos.save(m));
    }

    @Transactional(readOnly = true)
    public List<MovimientoResponse> recientes() {
        return movimientos.findTop100ByOrderByFechaHoraDescIdDesc().stream().map(MovimientoServiceImpl::aDto).toList();
    }

    static MovimientoResponse aDto(Movimiento m) {
        return new MovimientoResponse(m.getId(), m.getHerramienta().getId(),
                m.getHerramienta().getCodigo() + " - " + m.getHerramienta().getNombre(),
                m.getPersona().getNombre(), m.getUbicacion().getNombre(),
                m.getTipo(), m.getCondicion(), m.getNota(), m.getFechaHora(), m.getRegistradoPor());
    }
}
