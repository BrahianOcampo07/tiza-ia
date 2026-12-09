package com.tizaia.conversaciones;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ServicioConsumo {
    private final RepositorioConversaciones conversaciones;
    private final RepositorioMensajes mensajes;
    private final RepositorioConsumo consumo;

    public ServicioConsumo(RepositorioConversaciones conversaciones, RepositorioMensajes mensajes, RepositorioConsumo consumo) {
        this.conversaciones = conversaciones;
        this.mensajes = mensajes;
        this.consumo = consumo;
    }

    public long consultasDesde(UUID usuarioId, Instant desde) {
        return consumo.countByUsuarioIdAndCreadaGreaterThanEqual(usuarioId, desde);
    }

    public void registrar(UUID usuarioId) {
        consumo.save(new ConsultaConsumida(usuarioId));
    }

    @Transactional
    public void borrarTodoDe(UUID usuarioId) {
        List<UUID> ids = conversaciones.findByUsuarioIdOrderByActualizadaDesc(usuarioId).stream().map(Conversacion::id).toList();
        if (!ids.isEmpty()) {
            mensajes.deleteByConversacionIdIn(ids);
        }
        conversaciones.deleteByUsuarioId(usuarioId);
        consumo.deleteByUsuarioId(usuarioId);
    }
}
