package com.carped.inventario.service;

import com.carped.inventario.dto.MovimientoRequest;
import com.carped.inventario.exception.BusinessException;
import com.carped.inventario.model.*;
import com.carped.inventario.repository.*;
import com.carped.inventario.service.impl.MovimientoServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@org.mockito.junit.jupiter.MockitoSettings(strictness = org.mockito.quality.Strictness.LENIENT)
class MovimientoServiceImplTest {
    @Mock HerramientaRepository herramientas;
    @Mock PersonaRepository personas;
    @Mock UbicacionRepository ubicaciones;
    @Mock MovimientoRepository movimientos;
    MovimientoServiceImpl service;
    Herramienta h = new Herramienta();

    @BeforeEach
    void setUp() {
        service = new MovimientoServiceImpl(herramientas, personas, ubicaciones, movimientos);
        h.setId(1L); h.setCodigo("T-1"); h.setNombre("Taladro");
        Persona p = new Persona(); p.setId(2L); p.setNombre("Juan");
        Ubicacion u = new Ubicacion(); u.setId(3L); u.setNombre("Sodimac");
        when(herramientas.findByIdAndActivoTrue(1L)).thenReturn(Optional.of(h));
        when(personas.findByIdAndActivoTrue(2L)).thenReturn(Optional.of(p));
        when(ubicaciones.findByIdAndActivoTrue(3L)).thenReturn(Optional.of(u));
        when(movimientos.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    MovimientoRequest req(TipoMovimiento t, Condicion c) { return new MovimientoRequest(1L, 2L, 3L, t, c, null); }

    @Test void salidaPoneEnUso() {
        service.registrar(req(TipoMovimiento.SALIDA, null), "admin");
        assertEquals(EstadoHerramienta.EN_USO, h.getEstado());
    }

    @Test void noSeSacaDosVeces() {
        service.registrar(req(TipoMovimiento.SALIDA, null), "admin");
        assertThrows(BusinessException.class, () -> service.registrar(req(TipoMovimiento.SALIDA, null), "admin"));
    }

    @Test void noSeDevuelveLoQueNoSalio() {
        assertThrows(BusinessException.class, () -> service.registrar(req(TipoMovimiento.DEVOLUCION, null), "admin"));
    }

    @Test void devolucionBuenaLaDejaDisponible() {
        h.setEstado(EstadoHerramienta.EN_USO);
        service.registrar(req(TipoMovimiento.DEVOLUCION, Condicion.BUENA), "admin");
        assertEquals(EstadoHerramienta.DISPONIBLE, h.getEstado());
    }

    @Test void devolucionDanadaVaAReparacion() {
        h.setEstado(EstadoHerramienta.EN_USO);
        service.registrar(req(TipoMovimiento.DEVOLUCION, Condicion.DANADA), "admin");
        assertEquals(EstadoHerramienta.REPARACION, h.getEstado());
    }
}
