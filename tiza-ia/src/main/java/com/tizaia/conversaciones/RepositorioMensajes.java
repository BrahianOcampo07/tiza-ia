package com.tizaia.conversaciones;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioMensajes extends JpaRepository<Mensaje, UUID> {
    List<Mensaje> findByConversacionIdOrderByOrden(UUID conversacionId);

    List<Mensaje> findByConversacionIdAndOrdenGreaterThanOrderByOrden(UUID conversacionId, Long orden);

    List<Mensaje> findByConversacionIdOrderByOrdenDesc(UUID conversacionId, Pageable limite);

    long countByConversacionIdInAndAutorAndCreadoGreaterThanEqual(Collection<UUID> conversaciones, AutorMensaje autor, Instant desde);

    long countByConversacionId(UUID conversacionId);

    void deleteByConversacionId(UUID conversacionId);

    void deleteByConversacionIdIn(Collection<UUID> conversaciones);
}
