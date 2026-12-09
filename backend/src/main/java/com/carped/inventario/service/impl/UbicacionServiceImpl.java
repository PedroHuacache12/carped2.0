package com.carped.inventario.service.impl;

import com.carped.inventario.dto.*;
import com.carped.inventario.exception.NotFoundException;
import com.carped.inventario.model.Ubicacion;
import com.carped.inventario.repository.UbicacionRepository;
import com.carped.inventario.service.UbicacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service @RequiredArgsConstructor @Transactional
public class UbicacionServiceImpl implements UbicacionService {
    private final UbicacionRepository repo;

    @Transactional(readOnly = true)
    public List<UbicacionResponse> listar() {
        return repo.findByActivoTrueOrderByNombre().stream().map(this::aDto).toList();
    }

    public UbicacionResponse crear(UbicacionRequest req) {
        return aDto(repo.save(copiar(new Ubicacion(), req)));
    }

    public UbicacionResponse actualizar(Long id, UbicacionRequest req) {
        return aDto(copiar(buscar(id), req));
    }

    public void eliminar(Long id) { buscar(id).setActivo(false); }

    private Ubicacion buscar(Long id) {
        return repo.findByIdAndActivoTrue(id).orElseThrow(() -> new NotFoundException("Ubicación no encontrada: " + id));
    }
    private Ubicacion copiar(Ubicacion u, UbicacionRequest r) {
        u.setNombre(r.nombre()); u.setTipo(r.tipo()); u.setDireccion(r.direccion());
        return u;
    }
    private UbicacionResponse aDto(Ubicacion u) { return new UbicacionResponse(u.getId(), u.getNombre(), u.getTipo(), u.getDireccion()); }
}
