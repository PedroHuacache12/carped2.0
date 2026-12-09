package com.carped.inventario.service;

import com.carped.inventario.dto.*;
import java.util.List;

public interface PersonaService {
    List<PersonaResponse> listar();
    PersonaResponse crear(PersonaRequest req);
    PersonaResponse actualizar(Long id, PersonaRequest req);
    void eliminar(Long id);
}
