package com.tizaia.suscripciones;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Solo consultas derivadas (parametrizadas): ningún SQL armado a mano. */
public interface RepositorioSuscripciones extends JpaRepository<Suscripcion, UUID> {
    List<Suscripcion> findAllByOrderByCreadaDesc();

    List<Suscripcion> findByUsuarioIdOrderByCreadaDesc(UUID usuarioId);

    Optional<Suscripcion> findByUsuarioIdAndEstado(UUID usuarioId, EstadoSuscripcion estado);

    List<Suscripcion> findByUsuarioIdInAndEstado(Collection<UUID> usuarioIds, EstadoSuscripcion estado);

    List<Suscripcion> findByEstado(EstadoSuscripcion estado);

    boolean existsByUsuarioId(UUID usuarioId);

    long countByPlanIdAndEstado(Long planId, EstadoSuscripcion estado);

    void deleteByUsuarioId(UUID usuarioId);
}
