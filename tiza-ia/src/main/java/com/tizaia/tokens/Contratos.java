package com.tizaia.tokens;

import java.time.Instant;
import java.util.UUID;

public final class Contratos {
    private Contratos() {
    }

    /**
     * Consumo del usuario en el ciclo de su plan.
     *
     * @param limite cupo total del ciclo (plan + tokens adicionales)
     * @param nivelAviso 0, 80, 95 o 100: el umbral más alto alcanzado, para avisar al usuario
     */
    public record ConsumoTokens(long limitePlan, long extra, long limite, long consumido, long entrada, long salida,
                                long disponible, int porcentaje, int nivelAviso, Instant renovacion, boolean agotado) {
        public static ConsumoTokens de(ServicioTokens.Cupo c) {
            return new ConsumoTokens(c.limitePlan(), c.extra(), c.limite(), c.consumido(), c.entrada(), c.salida(),
                    c.saldo(), c.porcentaje(), c.nivelAviso(), c.renovacion(), c.agotado());
        }
    }

    public record MovimientoVista(UUID id, String tipo, long entrada, long salida, long total, boolean estimado,
                                  String modelo, String nota, UUID conversacionId, Instant creado) {
        public static MovimientoVista de(MovimientoTokens m) {
            return new MovimientoVista(m.id(), m.tipo().name(), m.entrada(), m.salida(), m.total(), m.estimado(),
                    m.modelo(), m.nota(), m.conversacionId(), m.creado());
        }
    }
}
