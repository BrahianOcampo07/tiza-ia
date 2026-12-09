package com.tizaia.ia;

/**
 * Respuesta del modelo con las métricas de uso que informa el proveedor. Los tokens son {@code null} cuando el
 * proveedor no los entrega (IA simulada o respuesta sin metadatos): en ese caso el cupo se descuenta con una
 * estimación y el movimiento queda marcado como estimado.
 *
 * @param tokensEntrada tokens de la petición (instrucciones + contexto + consulta)
 * @param tokensSalida tokens generados, incluido el razonamiento interno del modelo si el proveedor lo cobra
 * @param modelo modelo que respondió, o {@code null} si no se conoce
 */
public record RespuestaIa(String texto, Long tokensEntrada, Long tokensSalida, String modelo) {
    public static RespuestaIa sinMetricas(String texto) {
        return new RespuestaIa(texto, null, null, null);
    }

    public boolean tieneMetricas() {
        return tokensEntrada != null && tokensSalida != null;
    }
}
