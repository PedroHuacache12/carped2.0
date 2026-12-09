package com.carped.inventario.repository;

import com.carped.inventario.model.Ubicacion;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UbicacionRepository extends JpaRepository<Ubicacion, Long> {
    List<Ubicacion> findByActivoTrueOrderByNombre();
    Optional<Ubicacion> findByIdAndActivoTrue(Long id);
}
