package com.tizaia.conversaciones;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Toda consulta incluye al propietario: no hay forma de leer una conversación sin indicar de quién es
 * (RNF-04). No se expone {@code findById} para el uso de la aplicación.
 */
public interface RepositorioConversaciones extends JpaRepository<Conversacion, UUID> {
    List<Conversacion> findByUsuarioIdOrderByActualizadaDesc(UUID usuarioId);

    List<Conversacion> findByUsuarioIdAndArchivadaOrderByActualizadaDesc(UUID usuarioId, boolean archivada);

    Optional<Conversacion> findByIdAndUsuarioId(UUID id, UUID usuarioId);

    void deleteByUsuarioId(UUID usuarioId);
}
