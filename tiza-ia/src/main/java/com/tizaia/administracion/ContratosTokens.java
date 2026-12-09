package com.tizaia.administracion;

import com.tizaia.tokens.Contratos.MovimientoVista;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ContratosTokens {
    private ContratosTokens() {
    }

    public record ConsumoDia(LocalDate dia, long entrada, long salida) {
    }

    public record UsuarioConsumo(UUID usuarioId, String nombre, long entrada, long salida, long movimientos,
                                 BigDecimal costoUsd) {
    }

    /**
     * Estadísticas globales. Los costos son ESTIMADOS: tokens reales por la tarifa configurada
     * ({@code tiza.tokens.tarifa-*}), no una factura del proveedor.
     */
    public record ResumenTokens(Instant desdeMes, long entradaMes, long salidaMes, long movimientosMes, BigDecimal costoMesUsd,
                                long totalHistorico, BigDecimal costoHistoricoUsd, BigDecimal tarifaEntradaPorMillon,
                                BigDecimal tarifaSalidaPorMillon, List<ConsumoDia> porDia, List<UsuarioConsumo> topUsuarios) {
    }

    public record UsoUsuario(UUID usuarioId, String nombre, String correo, String plan, boolean suspendido, long limitePlan,
                             long extra, long limite, long consumido, long entrada, long salida, long disponible,
                             int porcentaje, Instant renovacion) {
    }

    public record DetalleTokens(UsoUsuario uso, List<MovimientoVista> movimientos) {
    }

    public record MovimientoAdmin(MovimientoVista movimiento, UUID usuarioId, String usuario) {
    }

    public record SolicitudAsignacionTokens(Long tokens, String nota) {
    }
}
