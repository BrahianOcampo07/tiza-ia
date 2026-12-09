package com.tizaia.conversaciones;

import java.time.Instant;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepositorioConsumo extends JpaRepository<ConsultaConsumida, UUID> {
    long countByUsuarioIdAndCreadaGreaterThanEqual(UUID usuarioId, Instant desde);

    void deleteByUsuarioId(UUID usuarioId);
}
