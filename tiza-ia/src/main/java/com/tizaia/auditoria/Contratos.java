package com.tizaia.auditoria;

import java.time.Instant;
import java.util.UUID;

/** Contratos JSON de la auditoría (RNF-05). Nunca incluyen contenido de conversaciones. */
public final class Contratos {
    private Contratos() {
    }

    public record EntradaAuditoria(UUID id, Instant momento, String actor, String accion, String etiquetaAccion, String entidad,
                                   String objetivo, String detalle, String resultado) {
    }
}
