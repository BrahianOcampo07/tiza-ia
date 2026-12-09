package com.tizaia.conversaciones;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * Registro mínimo de una consulta admitida por el plan (sin contenido). El cupo se calcula con estos registros y
 * no con los mensajes, para que eliminar una conversación no devuelva consultas ya consumidas.
 */
@Entity
@Table(name = "consulta_consumida")
public class ConsultaConsumida {
    @Id
    private UUID id;

    @Column(name = "usuario_id", nullable = false, updatable = false)
    private UUID usuarioId;

    @Column(nullable = false, updatable = false)
    private Instant creada;

    protected ConsultaConsumida() {
    }

    public ConsultaConsumida(UUID usuarioId) {
        this.id = UUID.randomUUID();
        this.usuarioId = usuarioId;
        this.creada = Instant.now();
    }
}
