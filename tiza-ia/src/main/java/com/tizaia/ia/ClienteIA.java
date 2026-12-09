package com.tizaia.ia;

import java.util.List;
import java.util.OptionalInt;
import java.util.function.Consumer;

public interface ClienteIA {
    /**
     * Envía la conversación y devuelve la respuesta del asistente en texto plano.
     *
     * @param turnos mensajes de UNA sola conversación, en orden; el último es siempre del usuario
     * @throws ErrorIa si el proveedor falla, tarda demasiado o responde algo inutilizable
     */
    String consultar(List<Turno> turnos);

    default RespuestaIa consultarConUso(List<Turno> turnos, String instruccionSistema) {
        return RespuestaIa.sinMetricas(consultar(turnos));
    }

    default RespuestaIa consultarEnFlujo(List<Turno> turnos, String instruccionSistema, Consumer<String> alFragmento) {
        RespuestaIa respuesta = consultarConUso(turnos, instruccionSistema);
        alFragmento.accept(respuesta.texto());
        return respuesta;
    }

    default OptionalInt limiteEntradaTokens() {
        return OptionalInt.empty();
    }
}
