package com.carped.inventario.service.impl;

import com.carped.inventario.dto.*;
import com.carped.inventario.exception.BusinessException;
import com.carped.inventario.exception.NotFoundException;
import com.carped.inventario.model.EstadoHerramienta;
import com.carped.inventario.model.Herramienta;
import com.carped.inventario.model.Movimiento;
import com.carped.inventario.repository.HerramientaRepository;
import com.carped.inventario.repository.MovimientoRepository;
import com.carped.inventario.service.HerramientaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service @RequiredArgsConstructor @Transactional
public class HerramientaServiceImpl implements HerramientaService {
    private final HerramientaRepository repo;
    private final MovimientoRepository movimientos;

    @Transactional(readOnly = true)
    public List<HerramientaResponse> listar(EstadoHerramienta estado, String q, Long personaId) {
        String texto = q == null || q.isBlank() ? null : q.trim();
        // Si se filtra por persona, solo tiene sentido ver lo que está EN_USO.
        EstadoHerramienta filtro = personaId != null ? EstadoHerramienta.EN_USO : estado;
        return repo.buscar(filtro, texto).stream()
                .map(h -> aDto(h, ultimo(h)))
                .filter(r -> personaId == null || personaId.equals(r.personaActualId()))
                .map(Interno::sinId)
                .toList();
    }

    @Transactional(readOnly = true)
    public HerramientaResponse obtener(Long id) {
        Herramienta h = buscar(id);
        return aDto(h, ultimo(h)).sinId();
    }

    public HerramientaResponse crear(HerramientaRequest req) {
        String codigo = req.codigo().trim();
        if (repo.existsByCodigo(codigo)) throw new BusinessException("Ya existe una herramienta con código " + codigo);
        Herramienta h = new Herramienta();
        h.setCodigo(codigo);
        return aDto(repo.save(copiar(h, req)), null).sinId();
    }

    public HerramientaResponse actualizar(Long id, HerramientaRequest req) {
        Herramienta h = buscar(id);
        h.setCodigo(req.codigo().trim());
        return aDto(copiar(h, req), ultimo(h)).sinId();
    }

    /** Solo transiciones manuales: DISPONIBLE, REPARACION o BAJA, y nunca mientras está EN_USO. */
    public HerramientaResponse cambiarEstado(Long id, EstadoRequest req) {
        Herramienta h = buscar(id);
        if (h.getEstado() == EstadoHerramienta.EN_USO || req.estado() == EstadoHerramienta.EN_USO)
            throw new BusinessException("El estado EN_USO solo cambia con una salida o devolución.");
        h.setEstado(req.estado());
        return aDto(h, null).sinId();
    }

    public void eliminar(Long id) {
        Herramienta h = buscar(id);
        if (h.getEstado() == EstadoHerramienta.EN_USO)
            throw new BusinessException("No se puede eliminar una herramienta que está en uso.");
        h.setActivo(false);
    }

    @Transactional(readOnly = true)
    public List<MovimientoResponse> historial(Long id) {
        buscar(id);
        return movimientos.findByHerramientaIdOrderByFechaHoraDescIdDesc(id).stream().map(MovimientoServiceImpl::aDto).toList();
    }

    private Herramienta buscar(Long id) {
        return repo.findByIdAndActivoTrue(id).orElseThrow(() -> new NotFoundException("Herramienta no encontrada: " + id));
    }
    private Movimiento ultimo(Herramienta h) {
        return h.getEstado() == EstadoHerramienta.EN_USO
                ? movimientos.findFirstByHerramientaIdOrderByFechaHoraDescIdDesc(h.getId()).orElse(null) : null;
    }
    private Herramienta copiar(Herramienta h, HerramientaRequest r) {
        h.setNombre(r.nombre()); h.setMarca(r.marca()); h.setSerie(r.serie());
        return h;
    }
    private Interno aDto(Herramienta h, Movimiento m) {
        return new Interno(new HerramientaResponse(h.getId(), h.getCodigo(), h.getNombre(), h.getMarca(), h.getSerie(), h.getEstado(),
                m == null ? null : m.getPersona().getNombre(), m == null ? null : m.getUbicacion().getNombre()),
                m == null ? null : m.getPersona().getId());
    }

    /** Respuesta + id de la persona, solo para poder filtrar sin exponerlo en la API. */
    private record Interno(HerramientaResponse r, Long personaActualId) {
        HerramientaResponse sinId() { return r; }
    }
}
