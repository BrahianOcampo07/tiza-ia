package com.tizaia.suscripciones;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioPlanes extends JpaRepository<Plan, Long> {
    List<Plan> findAllByOrderByPrecioAscNombreAsc();

    List<Plan> findByActivoTrueOrderByPrecioAscNombreAsc();

    Optional<Plan> findByPredeterminadoTrue();

    Optional<Plan> findByNombreIgnoreCase(String nombre);
}
