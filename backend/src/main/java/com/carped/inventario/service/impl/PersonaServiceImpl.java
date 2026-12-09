package com.carped.inventario.service.impl;

import com.carped.inventario.dto.*;
import com.carped.inventario.exception.NotFoundException;
import com.carped.inventario.model.Persona;
import com.carped.inventario.repository.PersonaRepository;
import com.carped.inventario.service.PersonaService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service @RequiredArgsConstructor @Transactional
public class PersonaServiceImpl implements PersonaService {
    private final PersonaRepository repo;

    @Transactional(readOnly = true)
    public List<PersonaResponse> listar() {
        return repo.findByActivoTrueOrderByNombre().stream().map(this::aDto).toList();
    }

    public PersonaResponse crear(PersonaRequest req) {
        return aDto(repo.save(copiar(new Persona(), req)));
    }

    public PersonaResponse actualizar(Long id, PersonaRequest req) {
        return aDto(copiar(buscar(id), req));
    }

    public void eliminar(Long id) { buscar(id).setActivo(false); }

    private Persona buscar(Long id) {
        return repo.findByIdAndActivoTrue(id).orElseThrow(() -> new NotFoundException("Persona no encontrada: " + id));
    }
    private Persona copiar(Persona p, PersonaRequest r) {
        p.setNombre(r.nombre()); p.setDni(blankANull(r.dni())); p.setTelefono(r.telefono());
        return p;
    }
    private String blankANull(String s) { return s == null || s.isBlank() ? null : s.trim(); }
    private PersonaResponse aDto(Persona p) { return new PersonaResponse(p.getId(), p.getNombre(), p.getDni(), p.getTelefono()); }
}
