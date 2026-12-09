package com.tizaia.cuentas;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioInstituciones extends JpaRepository<Institucion, Long> {
    Optional<Institucion> findByNombreIgnoreCase(String nombre);
}
