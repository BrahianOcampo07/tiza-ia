package com.tizaia.suscripciones;

/**
 * Estados que se guardan. «Vencida» no figura aquí: se deduce de la fecha de vencimiento de una suscripción
 * activa (ver {@link Suscripcion#estadoVisible}), así nunca queda desfasada respecto del reloj.
 */
public enum EstadoSuscripcion {
    ACTIVA,
    PENDIENTE,
    CANCELADA
}
