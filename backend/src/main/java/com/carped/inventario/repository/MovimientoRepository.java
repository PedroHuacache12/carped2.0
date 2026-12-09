package com.carped.inventario.repository;

import com.carped.inventario.model.Movimiento;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MovimientoRepository extends JpaRepository<Movimiento, Long> {
    List<Movimiento> findByHerramientaIdOrderByFechaHoraDescIdDesc(Long herramientaId);
    Optional<Movimiento> findFirstByHerramientaIdOrderByFechaHoraDescIdDesc(Long herramientaId);
    List<Movimiento> findTop100ByOrderByFechaHoraDescIdDesc();
}
