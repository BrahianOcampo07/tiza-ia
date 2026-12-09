package com.tizaia.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tizaia.conversaciones.Contratos.ResumenConversacion;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AgrupadorHistorialTests {
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final Instant AHORA = Instant.parse("2026-11-24T17:00:00Z");
    private final AgrupadorHistorial agrupador = new AgrupadorHistorial(Clock.fixed(AHORA, ZoneId.of("UTC")), BOGOTA);

    private static ResumenConversacion conversacion(String titulo, String instante) {
        return new ResumenConversacion(UUID.randomUUID(), titulo, Instant.parse(instante));
    }

    @Test
    @DisplayName("Agrupa en Hoy, Ayer, Últimos 7 días y Anteriores, conservando el orden y omitiendo grupos vacíos")
    void agrupaPorFecha() {
        var grupos = agrupador.agrupar(List.of(
                conversacion("a", "2026-11-24T16:00:00Z"),
                conversacion("b", "2026-11-23T20:00:00Z"),
                conversacion("c", "2026-11-18T20:00:00Z"),
                conversacion("d", "2026-10-01T20:00:00Z")));
        assertThat(grupos).extracting(AgrupadorHistorial.Grupo::titulo)
                .containsExactly("Hoy", "Ayer", "Últimos 7 días", "Anteriores");

        var soloHoy = agrupador.agrupar(List.of(conversacion("a", "2026-11-24T16:00:00Z")));
        assertThat(soloHoy).extracting(AgrupadorHistorial.Grupo::titulo).containsExactly("Hoy");
        assertThat(agrupador.agrupar(List.of())).isEmpty();
    }

    @Test
    @DisplayName("El día se calcula en la zona horaria configurada, no en UTC")
    void respetaLaZonaHoraria() {
        var grupos = agrupador.agrupar(List.of(conversacion("a", "2026-11-24T03:00:00Z")));
        assertThat(grupos).extracting(AgrupadorHistorial.Grupo::titulo).containsExactly("Ayer");
    }
}
