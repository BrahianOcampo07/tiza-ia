package com.tizaia.conversaciones;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.context.annotation.Configuration;

/**
 * Ventana de contexto que se envía al modelo ({@code tiza.contexto.*}). Es un límite TÉCNICO y de costo por consulta,
 * independiente del cupo comercial de tokens del plan ({@code tiza.tokens.*}).
 *
 * @param presupuestoTokens máximo de tokens de contexto por consulta; si el modelo informa un límite menor, manda el del modelo
 * @param margenModelo fracción del límite de entrada del modelo que se está dispuesto a usar (deja holgura para la respuesta)
 * @param umbralResumen fracción del presupuesto a partir de la cual se resumen los mensajes antiguos
 * @param mensajesRecientes mensajes finales que siempre se envían completos, sin resumir
 */
@ConfigurationProperties("tiza.contexto")
public record PropiedadesContexto(@DefaultValue("12000") long presupuestoTokens, @DefaultValue("0.8") double margenModelo,
        @DefaultValue("0.75") double umbralResumen, @DefaultValue("4") int mensajesRecientes) {
    @Configuration
    @EnableConfigurationProperties(PropiedadesContexto.class)
    static class Activacion {
    }
}
