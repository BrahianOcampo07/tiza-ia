package com.tizaia.suscripciones;

import com.tizaia.tokens.Contratos.ConsumoTokens;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class Contratos {
    private Contratos() {
    }

    public record PlanVista(Long id, String nombre, String descripcion, BigDecimal precio, String moneda,
                            Periodicidad periodicidad, int limiteConsultas, long limiteTokens, List<String> beneficios, boolean activo,
                            boolean predeterminado, long usuarios, boolean generaDocumentos) {
    }

    public record SolicitudPlan(String nombre, String descripcion, BigDecimal precio, String moneda,
                                Periodicidad periodicidad, Integer limiteConsultas, Long limiteTokens, List<String> beneficios,
                                Boolean generaDocumentos) {
    }

    public record SolicitudActivo(boolean activo) {
    }

    public record SolicitudAsignacion(UUID usuarioId, Long planId) {
    }

    public record SolicitudCambioDePlan(Long planId) {
    }

    public record SuscripcionVista(UUID id, UUID usuarioId, String usuario, String correo, Long planId, String plan,
                                   BigDecimal precio, String moneda, Periodicidad periodicidad, String estado,
                                   Instant inicio, Instant vencimiento) {
    }

    public record MiSuscripcion(PlanVista plan, String estado, Instant inicio, Instant vencimiento, long usadas,
                                long restantes, Instant reinicioDelCupo, boolean puedeConsultar, String aviso,
                                PlanVista planSolicitado, List<PlanVista> disponibles, ConsumoTokens tokens) {
    }
}
