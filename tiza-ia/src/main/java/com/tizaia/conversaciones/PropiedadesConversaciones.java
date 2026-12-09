package com.tizaia.conversaciones;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Configuration;

/**
 * Límites de conversaciones ({@code tiza.conversaciones.*}). Valores provisionales: se ajustan con la
 * línea base de rendimiento y costo (D12). El contexto que se envía a la IA se configura en
 * {@code tiza.contexto.*} ({@link PropiedadesContexto}).
 *
 * @param consultasPorMinuto consultas que un usuario puede enviar por minuto (control de costo, RNF-07)
 */
@ConfigurationProperties("tiza.conversaciones")
public record PropiedadesConversaciones(@DefaultValue("10") int consultasPorMinuto) {
    @Configuration
    @EnableConfigurationProperties(PropiedadesConversaciones.class)
    static class Activacion {
    }
}
