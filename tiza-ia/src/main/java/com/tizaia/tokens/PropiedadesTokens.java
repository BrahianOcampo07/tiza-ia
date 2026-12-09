package com.tizaia.tokens;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Configuration;

/**
 * Cupo comercial de tokens ({@code tiza.tokens.*}). No confundir con la ventana de contexto del modelo
 * ({@code tiza.contexto.*}): aquí se define cuánto puede gastar un usuario según su plan.
 *
 * @param reservaPorConsulta tokens que se aparta al admitir una consulta (se ajusta al valor real al terminar)
 * @param vigenciaReserva tiempo tras el cual una reserva abandonada (caída del servidor) deja de contar
 * @param tarifaEntradaPorMillon costo estimado en USD por millón de tokens de entrada (para estadísticas)
 * @param tarifaSalidaPorMillon costo estimado en USD por millón de tokens de salida (para estadísticas)
 */
@ConfigurationProperties("tiza.tokens")
public record PropiedadesTokens(@DefaultValue("4000") long reservaPorConsulta,
        @DefaultValue("10m") Duration vigenciaReserva,
        @DefaultValue("0.30") BigDecimal tarifaEntradaPorMillon,
        @DefaultValue("2.50") BigDecimal tarifaSalidaPorMillon) {
    @Configuration
    @EnableConfigurationProperties(PropiedadesTokens.class)
    static class Activacion {
    }
}
