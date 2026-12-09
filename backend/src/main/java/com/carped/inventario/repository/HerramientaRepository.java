package com.carped.inventario.repository;

import com.carped.inventario.model.EstadoHerramienta;
import com.carped.inventario.model.Herramienta;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface HerramientaRepository extends JpaRepository<Herramienta, Long> {
    Optional<Herramienta> findByIdAndActivoTrue(Long id);
    boolean existsByCodigo(String codigo);

    /** Filtros opcionales: estado y texto (código o nombre). */
    @Query("""
        select h from Herramienta h
        where h.activo = true
          and (:estado is null or h.estado = :estado)
          and (:q is null or lower(h.codigo) like lower(concat('%', cast(:q as string), '%'))
                          or lower(h.nombre) like lower(concat('%', cast(:q as string), '%')))
        order by h.codigo
        """)
    List<Herramienta> buscar(@Param("estado") EstadoHerramienta estado, @Param("q") String q);
}
